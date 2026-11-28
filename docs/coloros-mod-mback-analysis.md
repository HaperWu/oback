# coloros-mod 的 mBack 实现分析（复刻依据）

> 分析对象：`coloros-mod/`（package `com.rikumi.colorosmod`，MIT，Copyright (c) 2026 Rikumi Yu）
> 分析目的：为 OBack 定位「mBack」的真实 Hook 点，避免重新发明事件来源。
> 本文档为**阅读源码 + 对真机 dex 反查**得出的结论；OBack 未复制 coloros-mod 任何源码。

---

## 1. coloros-mod 的 mBack 关键文件

| 文件 | 行数 | 职责 |
|------|------|------|
| `hooks/GestureHooks.java` | 1846 | **核心**：Hook 安装、手势状态机、命中区域判定、导航（返回/桌面）注入 |
| `hooks/GestureTouchReplayHooks.java` | 391 | 原生事件捕获/回放抑制、触摸流「归属权」（claim）管理 |
| `hooks/MBackRecentsHooks.java` | 106 | Android 17+ 多任务接管（`RecentsTransitionHandler$RecentsController`） |
| `hooks/MBackQuickBackBypass.java` | 36 | system_server 侧 QuickBack 绕过 |
| `hooks/SystemUiHooks.java` | — | 调度入口：调用 `GestureHooks.hookMBack()` 与 `hookGestureTouchThrough()` |
| `hooks/TaskbarGestureHooks.java` | 695 | 平板任务栏 mBack（OBack 未移植） |
| `XposedInit.java` | 1461 | 模块入口、包名分发、设置读取（ContentProvider + 观察者 + 轮询） |
| `core/SettingsProvider.kt`（`SettingsProvider.java`） | 185 | 导出 Provider，向被 Hook 进程提供配置 |
| `ui/MainActivity.kt` | — | Compose 配置界面（`mback_enabled` 开关） |

---

## 2. mBack 的事件来源（coloros-mod 的设计）

mBack **没有自己造事件**，而是复用 ColorOS 系统 UI 自带的「手势条手柄」通道，共有 3 条：

| 通道 | 目标类 | 目标方法 | Hook 时机 | 作用 |
|------|--------|----------|----------|------|
| **HANDLE** | `com.oplus.systemui.navigationbar.gesture.sidegesture.OplusNavigationHandle` | `handleValidTouchEvent(MotionEvent)` | BEFORE | ColorOS 原生「点手柄 = 返回」。coloros-mod 在这里吞掉原生实现并接管手势 |
| **WINDOW** | `com.android.systemui.navigationbar.views.NavigationBarFrame`（兼容旧的 `com.android.systemui.navigationbar.NavigationBarFrame`） | `dispatchTouchEvent(MotionEvent)` | BEFORE | 导航条窗口原始触摸流 |
| **MONITOR** | `com.oplus.systemui.navigationbar.gesture.sidegesture.SideGestureDetector` | `onMotionEventImpl(MotionEvent)` | BEFORE | Android 17+ 的输入监听通道，能更早拿到原始事件 |

另有三条辅助 Hook：

| 目的 | 目标类 | 目标方法 |
|------|--------|----------|
| 抑制原生回放（避免动作执行两次） | `com.oplus.systemui.navigationbar.gesture.OplusInputInjector` | `injectMotionEvent(MotionEvent)` / `injectAllEvent(MotionEvent, MotionEvent, List)` |
| 跟踪导航栏可见性（输入法/通知栏弹出时禁用） | `com.android.systemui.navigationbar.views.NavigationBarView` | `setWindowVisible(boolean)` |
| QuickBack 绕过（Android 17+） | `com.android.server.wm.QuickBackInputPolicy` | `interceptKeyEventToLauncherIfNeed(KeyEvent)` |

---

## 3. 关键实现细节（源码级）

### 3.1 归属权（claim）机制 —— `GestureTouchReplayHooks`

- `WINDOW_MBACK` / `MONITOR_MBACK` 两张表记录「这条触摸流归谁管」（最多 32 条）。
- `CONSUMED` 记录「这条流已被模块消费」，用于丢弃原生注入。
- `handleNativeMBackTouch()` 的第一件事就是：
  > 若 `ownsWindowMBack || ownsMonitorMBack` → **返回 true（吞掉原生事件）**。
  这保证「谁先接管谁说了算」，不会既走原生返回又走模块动作。

### 3.2 手势状态机 —— `GestureHooks.handleMBackTouch()`

```
DOWN   → 记录 Gesture{downTime, downX, downY}
       → post 长按任务（downTime + ViewConfiguration.getLongPressTimeout()，即 500ms）
MOVE   → |dx| > 20dp 或 dy < -20dp → cancelled = true，取消长按，隐藏水波纹
       → 未长按且 eventTime-downTime >= timeout → 触发长按
UP     → tap = (eventTime-downTime < timeout)
       → 未取消 && 未长按 && tap  → 轻触动作（返回）
       → 未取消 && 已长按          → 只补一次触感反馈
CANCEL / POINTER_DOWN → 取消手势
```

- **长按在到达阈值时立即触发**（不是松手时），与 coloros-mod 1.6.6 版说明一致。
- 滑动阈值 20dp 用于区分「点按」与「上滑」。

### 3.3 命中区域 —— `isInMBackBarRange()`

```
x ∈ [handle.getLocationOnScreen()[0] - padding, left + width + padding]
padding = round(getMBackBandPaddingDp() * density)
getMBackBandPaddingDp() = min(gestureBarHeightDp / 2 + 4, 8)
```
异常时 **fail-open（放行）**。

### 3.4 导航（返回 / 桌面）—— `triggerNavigation()`

```
home → injectKey(KEYCODE_HOME) → 失败则 dispatchNavigationButton(navView, HOME)
back → (SDK>=37 && injectKey(KEYCODE_BACK, mBackMarker=true))
       → 失败则 dispatchNavigationButton(navView, BACK)
       → 再失败则 injectKey(KEYCODE_BACK)
```

- `injectKey()`：反射 `android.hardware.input.InputManagerGlobal`（回退 `android.hardware.input.InputManager`），
  `getInstance().injectInputEvent(ev, 0)`，flags = `FLAG_FROM_SYSTEM | FLAG_VIRTUAL_HARD_KEY`
  （带 mBack 标记时追加 `FLAG_FALLBACK`），source = `InputDevice.SOURCE_KEYBOARD`，
  down/up 成对，up 最多重试 2 次。
- `dispatchNavigationButton()`：拿 `NavigationBarView.getHomeButton()/getBackButton()`
  → `getCurrentView()` → 校验 int 字段 `mCode` → `setLongField("mDownTime")` →
  `sendEvent(ACTION_DOWN/UP, flags, now)`，复用系统自身的按钮视图，保证动画与手势条一致。
- **Android 16(SDK 36) 上 `FLAG_FALLBACK` 标记的 BACK 不会被 QuickBack 吞**，
  但 coloros-mod 仍保留 `SDK>=37` 门控（`QuickBackInputPolicy` 在 SDK 36 不存在）。

### 3.5 QuickBack 绕过 —— `MBackQuickBackBypass`

```java
if (event.getKeyCode() == KeyEvent.KEYCODE_BACK
        && (event.getFlags() & KeyEvent.FLAG_FALLBACK) != 0) {
    param.setResult(false);   // 放行带 FLAG_FALLBACK 的 BACK
}
```
类：`com.android.server.wm.QuickBackInputPolicy`，方法：`interceptKeyEventToLauncherIfNeed(KeyEvent)`，
仅在 **SDK >= 37** 时安装。

### 3.6 可见性判定 —— `isNavigationBarVisible()`

组合判断：
1. 手柄非空、已 attach、已 show、window 可见；
2. 祖先链 alpha > 0.01；
3. `NavigationBar.setWindowVisible()` 记录的可见性表；
4. `CommandQueue.onSystemBarAttributesChanged()` 传入的 `requestedTypes` 是否含导航栏。

---

## 4. coloros-mod 的配置与作用域

### 4.1 模块描述文件（`app/src/main/resources/META-INF/xposed/`）

| 文件 | 内容 |
|------|------|
| `java_init.list` | `com.rikumi.colorosmod.XposedInit` |
| `module.prop` | `minApiVersion=102`、`targetApiVersion=102`、`staticScope=false`、`autoHotReload=true` |
| `scope.list` | launcher、systemui、pscanvas、safecenter、securitypermission、settings、wallpapers、media module、**system**、weather2、oneplus.weather、heytap.market、packageinstaller、athena |

### 4.2 配置存储

- 存储：设备保护存储 `SharedPreferences("settings")`（`createDeviceProtectedStorageContext`）。
- 跨进程读取：导出 ContentProvider `com.rikumi.colorosmod.settings`，
  `query("__all__")` 返回 `{"k","v"}` 两列；单键查询返回 `{"v"}` 一列，值为 int。
- 被 Hook 进程侧：内存快照 + 粘性缓存 + ContentObserver（250ms 合并）+ 5s 首次等待 + 指数退避重试。

### 4.3 mBack 相关配置项

| key | 类型 | 默认 | 含义 |
|-----|------|------|------|
| `mback_enabled` | bool | false | mBack 总开关（界面文案「启用 mBack」） |
| `gesture_bar_height_enabled` | int | 0 | 是否自定义手势条高度 |
| `gesture_bar_height_dp` | int | 12 | 自定义高度（参与命中区域 padding 计算） |
| `gesture_touch_through_enabled` | bool | false | 手势条触摸穿透 |
| `gesture_bar_long_press_disable_enabled` | bool | true | 禁用长按 |

---

## 5. 真机校验（OnePlus PKR110 / ColorOS 16 / Android 16, SDK 36）

用 `dexdump -i` 反查设备上的 SystemUI dex：

| 目标 | 是否存在 | 说明 |
|------|----------|------|
| `com.oplus.systemui.navigationbar.gesture.sidegesture.OplusNavigationHandle` | ✅ | `handleValidTouchEvent(MotionEvent)V`；字段 `mHandleBottom/mHeight/viewScreenLeft/mGestureDetector/isKeyguardShowing/isMultitouch/mMoveThreshold`；**未重写 `onTouchEvent`** → 触点不是直接打在它身上，而是由它内部判定 |
| `com.oplus.systemui.navigationbar.gesture.sidegesture.SideGestureDetector` | ✅ | `onMotionEventImpl(MotionEvent)V`；字段 `mSideGestureHomeHandleAnimation`（→`mHome`）、`mSideGestureConfiguration`（`SideGestureConfigurationEx`）、`mDisplaySize`、`mDisplayId`、`mNavBarHidden`、`mTouchSlop`、`mLongPressTimeout` |
| `com.oplus.systemui.navigationbar.gesture.OplusInputInjector` | ✅ | `injectAllEvent(MotionEvent,MotionEvent,List)V`、`injectMotionEvent(MotionEvent)V` |
| `com.android.systemui.navigationbar.views.NavigationBarFrame` | ✅ | `dispatchTouchEvent(MotionEvent)Z` |
| `com.android.systemui.navigationbar.views.NavigationBarView` | ✅ | `getHomeButton/getBackButton/getRecentsButton/getCurrentView/setSlippery/setWindowVisible`、`mPanelExpansionInteractor` |
| `com.android.systemui.navigationbar.NavigationBarFrame` / `NavigationBarView` / `NavigationBar` | ❌ | 只有 `.views.*` 变体 → 保留旧前缀作为兼容回退 |
| `com.android.systemui.statusbar.CommandQueue` | ✅ | `onSystemBarAttributesChanged` |
| `com.android.wm.shell.recents.RecentsTransitionHandler$RecentsController` | ✅ | 多任务接管用 |
| `com.android.server.wm.QuickBackInputPolicy`（services.jar） | ❌ | Android 16 无 QuickBack → system_server Hook 在 SDK 36 必然跳过（coloros-mod 同理） |
| `android.hardware.input.InputManagerGlobal` / `InputManager`（framework.jar） | ✅ | 注入按键用；`KeyEvent.FLAG_FALLBACK`、`FLAG_VIRTUAL_HARD_KEY`、`KEYCODE_APP_SWITCH` 均存在 |

---

## 6. OBack 的复刻方案（对照表）

| coloros-mod | OBack | 差异说明 |
|-------------|-------|----------|
| `GestureHooks.hookMBack()`：handle + `GestureTouchReplayHooks.hook()` + `MBackRecentsHooks.hook()` | `MBackHooks.hookSystemUi()`：handle +（SDK≥37）monitor + injector | 去掉了 `MBackRecentsHooks`（依赖 Android 17 内部实现，风险高） |
| `GestureTouchReplayHooks`（claim/consumed/pending） | `MBackClaims`（window/monitor/handle 归属 + consumed） | 精简版：只保留归属与消费标记，去掉 pending 回放队列 |
| `GestureHooks.handleMBackTouch()` 状态机 | `MBackEngine` 状态机 | 增加「双击 / 按压」两类判定 |
| `GestureHooks.triggerNavigation()` | `MBackNavigator.navigate()` | 同逻辑：注入按键 → 按钮视图回退 |
| `MBackQuickBackBypass` | `QuickBackBypass` | 完全一致（SDK≥37 门控、FLAG_FALLBACK 判定） |
| `MBackSurface` 水波纹浮层 | 未实现 | 避免向系统 UI 插入 View，改用 `performHapticFeedback` |
| Compose + COUI 设置页 | 原生 AppCompat 设置页 | 降低构建依赖 |
| `SettingsProvider` + 观察者 + 轮询 | `ObSettingsProvider` + `ObSettingsClient`（**远端偏好 + Provider + 广播 三通道**） | Provider 方案在 ColorOS 16 被 `OplusAppStartupManager` 拦截，必须补框架级通道；authority 改为 `io.github.haperwu.oback.settings` |
| `mback_enabled` | `mback_enabled`（默认 **true**） | 默认开启，方便直接验收 |
| 仅「单击 + 长按」 | 「单击 + 双击 + 按压 + 长按」 | 任务要求 |

**Hook 点（类名 / 方法名 / 时机 / 参数 / 阈值）与 coloros-mod 保持一致**，
差异集中在「动作模型扩展」与「去掉高风险浮层与多任务接管」两点。

---

## 7. 真机运行期验证（ColorOS 16 / Android 16, SDK 36, LSPosed 2.2.1, API 102）

### 7.1 手柄事件到底走哪条通道（dex 调用点反查 + 运行期日志）

- `OplusNavigationHandle` 的方法集合只有
  `handleValidTouchEvent / onDraw / onLayout / shouldHandlePress / abortCurrentGesture /
  inGestureXRange / isMultitouch / isKeyguardShowing / setKeyguardState / setDelayTouchFeedback`，
  **没有 `onTouchEvent`，也没有 `onAttachedToWindow`** → 它是纯自绘 View，不是触摸目标。
- `handleValidTouchEvent(MotionEvent)V` 的**唯一调用点**在
  `SideGestureDetector$$ExternalSyntheticLambda1.f$1.run()`（classes6.dex 调用点 `25f994`），
  该 lambda 链路上有 `SideGestureDetector.onMotionEventImpl(MotionEvent)` → 原生「点手柄返回」
  由 **输入监听（InputMonitor）通道**驱动。
- 运行期日志佐证：所有手势事件的 `source` 恒为 `HANDLE`，
  `NavigationBarFrame.dispatchTouchEvent` 从未命中（没有 `frame:` 日志）。
  → **ColorOS 16 上 coloros-mod 的 WINDOW 通道同样收不到手柄事件**，
  真正生效的拦截点只有 `OplusNavigationHandle.handleValidTouchEvent`。
- coloros-mod 为此还Hook 了 `OplusInputInjector.injectAllEvent / injectMotionEvent`
  来吞掉系统自己注入的回放事件 —— 该门控是 `SDK_INT >= 37`，
  在 Android 16 上不安装（OBack 保持同样的门控，日志 `sdk=36: monitor/injector hooks not needed`）。

### 7.2 手势区触摸"穿透"到下层应用 —— 系统行为，非模块引入

在配置页 `dispatchTouchEvent` 打点，三组对照（每组都 `am start` 拉起模块 App、
`input tap 540 2340`）：

| 场景 | 下层 Activity 是否收到 DOWN/UP | 模块是否触发动作 |
|------|------------------------------|------------------|
| 总开关关闭（`mback_enabled=false`） | ✅ 收到 | ❌ 无 `action=` 日志（原生行为接管） |
| 总开关开启 + 单击动作=不执行 | ✅ 收到 | ❌ 无动作 |
| 总开关开启 + 单击动作=返回 | ✅ 收到 | ✅ `action=BACK kind=0` |

→ ColorOS 16 的手势条区域本身不消费触摸，下层应用必然收到；
OBack 的开关只决定**是否接管手势动作**，不改变触摸分发。

### 7.3 原生「点手柄返回」是否被抑制

总开关开启且单击动作设为「不执行」时，配置页 Activity **没有被 finish**
（原生行为会 finish 它），说明我们吞掉 `handleValidTouchEvent` 成功抑制了原生返回；
把总开关关掉后原生返回立即恢复。

### 7.4 配置通道在 ColorOS 上的可用性

| 通道 | 结果 |
|------|------|
| ContentProvider（coloros-mod 方案） | ❌ 被拦截：`W/OplusAppStartupManager: prevent start io.github.haperwu.oback … by contentprovider com.android.systemui` → `E/ActivityThread: Failed to find provider info for io.github.haperwu.oback.settings` |
| 框架远端偏好 `getRemotePreferences` | ✅ 可用；**模块 App 未运行时**也能读到（`settings refreshed from remote: 11 keys`） |
| 显式广播 | ✅ 可用，改配置后即时刷新（`settings refreshed from broadcast`） |

→ OBack 采用「远端偏好优先，Provider/广播兜底」的三通道方案，绕开 ColorOS 的后台拉起限制。

## 8. 「避免手势区域点击穿透」：coloros-mod 的做法与 OBack 的 Android 16 适配

### 8.1 coloros-mod 的三条机制

| # | 机制 | 源码位置 | 说明 |
|---|------|----------|------|
| 1 | 摘掉导航栏窗口的 `FLAG_SLIPPERY` | `GestureHooks.java:287`（`1 << 29`）、`GestureTouchWindowState.updateFlag`(:527-536)、`syncGestureTouchWindow`(:395-417)、`hookGestureTouchWindow`(:419-503) | Hook `WindowManagerImpl.addView` / `WindowManagerGlobal.updateViewLayout`，把 `params.flags &= ~FLAG_SLIPPERY` 后用 `updateViewLayout` 下发 |
| 2 | 插入手势带拦截层 `GestureBlockSurface` | `GestureHooks.java:1623-1658` | 一个 `setWillNotDraw(true)` 的 View 加到导航栏宿主 FrameLayout 的 index 0，`OnTouchListener` 返回 true 吃掉触摸并转交 mBack；激活条件 `isGestureBlockActive`(:969-974) |
| 3 | 裁剪 `touchableRegion` | `GestureHooks.java:651-693`、:708-719 | Hook 导航栏的 `OnComputeInternalInsetsListener.onComputeInternalInsets`，把 `touchableRegion` 设为 `(0, topY, width, height)` 并 `setTouchableInsets(3)`；定位方式为 `NavigationBar.getDeclaredField("mOnComputeInternalInsetsListener").getType()` |

开关：`XposedInit.java:221-222` `KEY_GESTURE_TOUCH_THROUGH_ENABLED = "gesture_touch_through_enabled"`，
文案「避免手势区域点击穿透」/ "Prevent tap-through in gesture area"，默认 `false`（即默认防穿透）。

### 8.2 ColorOS 16 / Android 16 上的实测差异

1. **机制 1 不够**：只摘 `FLAG_SLIPPERY` 时导航栏窗口仍带 `FLAG_NOT_TOUCHABLE`，
   且 `dumpsys window` 显示导航栏的 `tappableElement` InsetsSource 的 `frame=[0,0][0,0]`（空），
   → 导航栏窗口根本不是触摸目标，触摸直接落到下层应用。
2. **机制 2 收不到事件**：手势条触摸由 `SideGestureDetector` 的输入监听链路驱动，
   `NavigationBarFrame.dispatchTouchEvent` 不参与；往导航栏窗口里插 View 拦不到这批触摸。
3. **机制 3 的 API 变了**：Android 16 的 `ViewTreeObserver.InternalInsetsInfo` 已经
   **删除** `setTouchableRegion(Rect)` 与 `setTouchableRegion(int,int,int,int)`，
   只剩 `public final Region touchableRegion` 与包级 `int mTouchableInsets`；
   而 ColorOS 的导航栏窗口 `fillx132`、手柄又不在这个窗口里，
   用手柄坐标算出来的区域会落在窗口之外 → 交集为空 → 依然无效。
   正确做法：把区域设成**导航栏窗口自身**（`0,0,width,height`），并清掉 `FLAG_NOT_TOUCHABLE`。

### 8.3 OBack 的实现（`hook/NavWindowTouchTargetHooks.kt`）

1. `hookWindowLayout`：Hook `WindowManagerImpl.addView` / `WindowManagerGlobal.updateViewLayout` /
   `WindowManagerImpl.updateViewLayout`（BEFORE），记录原始 flags；
   开启防穿透时 `flags = original and (FLAG_NOT_TOUCHABLE.inv() and FLAG_SLIPPERY.inv())`，
   关闭时恢复原值并 `updateViewLayout` 下发。
2. `hookSetSlippery` / `hookOplusUpdateSlippery`：`NavigationBarView.setSlippery`、
   `com.oplusos.systemui.navigationbar.OplusNavigationBarView.updateSlippery` 之后再清一次 flag。
3. `hookInsetsListener`：反射 `com.android.systemui.navigationbar.views.NavigationBar` 的
   `mOnComputeInternalInsetsListener` 字段（本机类型是 `NavigationBar$$ExternalSyntheticLambda10`），
   Hook 其 `onComputeInternalInsets(ViewTreeObserver$InternalInsetsInfo)`，
   直接改写 `touchableRegion`（`Region.set(l,t,r,b)`）与 `mTouchableInsets = 3`。
   > 另有 `WindowInsets.Builder.setTouchableRegion(...)` 的新 API 形态作为兼容分支。
4. `gestureBand()` 取导航栏窗口自身尺寸（`(0,0,w,h)`），而不是手柄坐标 —— 见 8.2 第 3 条。

### 8.4 实测结论

| 场景 | 下层 Activity 是否收到手势条 DOWN/UP | 模块动作 | 系统上滑回桌面 |
|------|-------------------------------------|----------|----------------|
| 防穿透 **开** | ❌ 不再收到 | ✅ 正常触发一次 | ✅ 正常（焦点切到 Launcher） |
| 防穿透 **关** | ✅ 收到（ColorOS 原始行为） | ✅ 正常触发一次 | ✅ 正常 |

副作用：开启后 **HANDLE 与 WINDOW 两条通道会同时收到同一笔触摸**（downTime 相差 1~2ms），
模块用 80ms 时间窗 + 最近手势 downTime 记忆去重，保证一次手势只触发一个动作。


---

## 9. 设置界面的双主题引擎（OBack 特有，coloros-mod 无对应项）

coloros-mod 的配置页是 **Compose + COUI**（`com.oplusos:co-ui-kmp` 1.1.0）单风格实现；
OBack 1.2.0 把配置页重写为 **Compose 双主题**，两套设计语言共用同一份状态模型。

| 项 | Material 3 侧 | Miuix 侧 |
|----|---------------|----------|
| 主题根 | `androidx.compose.material3.MaterialTheme`（API 31+ 动态取色，低版本回落品牌色） | `top.yukonga.miuix.kmp.theme.MiuixTheme(controller = ThemeController(ColorSchemeMode.System))` |
| 顶栏 | `TopAppBar` | `SmallTopAppBar` |
| 分区标题 | `Text(typography.titleSmall)` | `SmallTitle` |
| 风格选择 | `FilterChip` ×2 | `RadioButtonPreference` ×2 |
| 开关行 | `ListItem` + `Switch` | `SwitchPreference` |
| 动作下拉 | `ListItem` + `DropdownMenu` | `OverlayDropdownPreference`（弹层走 Miuix `Scaffold` 的 `popupHost`） |
| 数值滑杆 | `ListItem` + `Slider` | `SliderPreference` |
| 关于区 | 文本 | `Card` + `Text` |

状态与持久化：

- 状态对象 `ui/ObSettingsState.kt`（Compose `mutableIntStateOf` / `mutableStateOf`）
  持有设备保护存储 `SharedPreferences("settings")` 的全部配置项；
- 主题选择存于 key `oback_theme_style`（`0` = Material 3，`1` = Miuix），默认 `0`；
- 根 Composable `ui/ThemeEngine.kt#ObThemeRoot(state)` 按 `state.themeStyle` 分发到
  两个同构界面，**状态一变 Compose 立即重组**，因此切换是零延迟的、无需重启 App；
- 任一设置项变更都会 `publish()`：写盘 → `ObConfig.notifyChanged()`（Provider 通知）
  → `ObRemoteSettings.publishCurrent()`（框架远端偏好），三通道下发到 SystemUI。

依赖与构建约束（与 coloros-mod 的差异来源）：

| 依赖 | 版本 | 说明 |
|------|------|------|
| `top.yukonga.miuix.kmp:miuix-ui-android / miuix-preference-android / miuix-icons-android` | 0.9.5-rc01 | AAR 元数据要求 `minCompileSdk=37` + `minCompileMinorSdk=2` ⇒ 需 `compileSdk 37` + `compileSdkMinor 2`（SDK 平台目录 `android-37.2`） |
| `androidx.compose.material3:material3` | 1.5.0 | MD3 稳定版 |
| `androidx.activity:activity-compose` | 1.13.0 | `ComponentActivity.setContent` |
| `org.jetbrains.kotlin:kotlin-gradle-plugin` + `org.jetbrains.kotlin.plugin.compose` | 2.4.21 | Miuix 由 Kotlin 2.4.21 编译；AGP 9.1 内置的 Kotlin 2.2.10 读不到其元数据，必须显式声明 |

真机验证（release 包，ColorOS 16 / Android 16 / LSPosed 2.2.1 / API 102）：

- 设置页以 Material 3 渲染；点「Miuix」芯片后**立即**变为 Miuix 风格（截图对比确认）；
- Miuix 下拉弹层正常弹出并可选中，选中后
  `content query --uri content://io.github.haperwu.oback.settings/mback_action_tap` → `v=3`；
- 「恢复默认设置」后 `oback_theme_style=0` / `mback_action_tap=1` / `mback_enabled=1`；
- 主题切换不影响手势：`action=HOME kind=2`（按压 250ms）、`action=HOME kind=3`（长按 900ms）。

---

## 10. 手势条触摸反馈（`MBackSurface`）的移植

coloros-mod 的手势条按下时会在条上出现一圈白色光晕，实现在
`GestureHooks.MBackSurface`（:1524-1621），OBack 1.3.0 已完整移植（`hook/MBackRipple.kt`）。

### 10.1 coloros-mod 的做法

| 环节 | coloros-mod | OBack |
|------|--------------|-------|
| 覆盖层类型 | `MBackSurface extends View`（自绘光晕） | `RippleSurface extends View`（同构） |
| 背景 | `RippleDrawable(argb(64,255,255,255), null, GradientDrawable(WHITE, cornerRadius=1000f))` | 完全一致 |
| 宿主 | `findMBackHost(handle)`：向上的最近 `FrameLayout`，优先类名含 `NavigationBarFrame` | 一致（深度上限 16） |
| 插入位置 | `host.addView(surface, 0, lp)`（index 0，盖在手柄下） | 一致 |
| 尺寸 | `width = handle.width + 2*padding`，`height = mHeight + 2*padding` | 一致 |
| 位置 | `centerX = handle 中心`；`centerY = handle 底 - mHandleBottom - mHeight/2` | 一致（`mHeight` / `mHandleBottom` 用反射读） |
| 显示 | `setAlpha(1f)` → `VISIBLE` → `setPressed(true)` → `setHotspot(中心)` | 一致（hotspot 先于 pressed） |
| 隐藏 | `setPressed(false)` → 延迟 `MBACK_RIPPLE_HIDE_DELAY_MS = 280ms` → `INVISIBLE` | 一致 |
| 保存引用 | `XposedHelpers.setAdditionalInstanceField(handle, "mback_surface", …)` | `View.setTag(R.id.oback_ripple_surface, …)` |
| 创建时机 | Hook `onAttachedToWindow` / `onLayout` 预创建 | **首次 DOWN 惰性创建** |

### 10.2 为什么改成惰性创建

ColorOS 16 的 `OplusNavigationHandle` 是纯自绘 View，**没有 `onAttachedToWindow`、也没有 `onTouchEvent`**
（见 §7.1 的 dex 反查），所以 coloros-mod 那两个预创建 Hook 在本机根本装不上
（`hookMBack` 里 `syncMBackSurface` 的两个回调不会触发）。
OBack 改为在手势 DOWN 时首次创建覆盖层，之后复用（覆盖层挂在宿主里，不重复添加），
效果一致且少了两次无效 Hook。

### 10.3 真机验证（ColorOS 16 / Android 16）

- 宿主确认：`ripple shown host=NavigationBarFrame size=408x60 at (336,75)`
  → 覆盖层确实挂在导航栏窗口的 `NavigationBarFrame` 里（x 336~744 正好是 120dp 手柄 + 两侧 8dp 容差）。
- 视觉对比：未触摸 = 纯白条；按住 = 手势条外一圈半透明白色胶囊
  （条中心像素 `(2,4,19)` → `(55,56,68)`，最大通道差 53）。
- 关闭 `mback_ripple_enabled` 后：像素差 0，日志不再出现 `ripple shown`。
- 四类手势与上滑取消均不受影响；SystemUI 无崩溃。


## 11. v1.4.0 新增：自定义 Shell 动作与「隐藏 OBack 自己的桌面图标」

### 11.1 自定义 Shell 动作

| 层次 | 实现 |
| --- | --- |
| 配置 | `ObConfig.KEY_CMD_TAP / KEY_CMD_DOUBLE_TAP / KEY_CMD_PRESS / KEY_CMD_LONG_PRESS`，动作为 `ACTION_CUSTOM = 4` |
| 存储 | ContentProvider 增加第三列 `s` 传字符串；远端偏好 `putString`；广播拆成 `EXTRA_KEYS` / `EXTRA_TEXT` 两个 Bundle |
| 执行 | `hook/ShellRunner.kt`：守护线程 + `ProcessBuilder("sh","-c",cmd)`，10 秒超时后 `destroyForcibly`，输出截断 256 字符写日志 |
| 触发 | `MBackEngine.perform()` 读到 `ACTION_CUSTOM` → `ShellRunner.run(...)` 并 return（不再走导航注入） |

命令在 **SystemUI 进程**（`system` 用户，SELinux 域 `system_app`）中执行，因此：

- 能力很强（能 `input` / `am` / `settings` 等）；
- 但写文件被 SELinux 拦（`/data/local/tmp`、`/data/system` 均 `Permission denied`），
  这一点在 README 与日志里都做了说明。

### 11.2 「隐藏 OBack 自己的桌面图标」

需求澄清（用户原话）：「隐藏应用图标是隐藏 oback 本身不是隐藏其他应用，所以不用作用于 launcher」。
因此 **不需要** Hook 桌面进程，也 **不需要** `com.android.launcher` 作用域。

实现（`core/ObLauncherIcon.kt`）：

```kotlin
val component = ComponentName(context.packageName, "io.github.haperwu.oback.ui.ConfigActivityLauncher")
context.packageManager.setComponentEnabledSetting(
    component,
    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,   // 隐藏
    PackageManager.DONT_KILL_APP
)
```

- 被禁用的是带 `LAUNCHER` intent-filter 的 **activity-alias**，系统桌面 / 应用抽屉
  会把它从图标列表里去掉；
- LSPosed 管理器打开设置页走的是 `de.robv.android.xposed.category.MODULE_SETTINGS`
  → `.ui.ConfigActivity`（真正的 Activity），不受别名禁用影响；
- `OBackApplication.onCreate` 与 `ObSettingsState` 初始化时都会按配置对齐一次，
  兼容「重装 APK 后组件状态被系统复位」的情况。

### 11.3 与 coloros-mod 的差异

| 能力 | coloros-mod | OBack |
| --- | --- | --- |
| 自定义动作 | 无（只有 返回 / 桌面 / 多任务） | 有：四类手势各可绑定一条自定义 shell 命令 |
| 隐藏桌面图标 | 无 | 有：隐藏 OBack 自身图标（不涉及 launcher 作用域） |


### 11.4 真机验证的可用命令配方与限制

自定义 Shell 在 SystemUI 进程（`system` 用户，`u0_a235`）中执行，实测结论：

| 命令 | 结果 |
| --- | --- |
| `monkey -p com.oplus.camera -c android.intent.category.LAUNCHER 1` | ✅ 相机打开（`mFocusedApp=com.oplus.camera/.Camera`） |
| `monkey -p com.android.settings -c android.intent.category.LAUNCHER 1` | ✅ 设置打开 |
| `input keyevent KEYCODE_HOME` / `KEYCODE_APP_SWITCH` | ✅ exit=0，桌面 / 最近任务正常 |
| `am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p com.oplus.camera` | ❌ exit=255，系统日志 `Permission Denial: package=com.android.shell does not belong to uid=10235` |
| `cmd activity start-activity ...` | ❌ exit=255（同上） |
| `su -c 'am start ...'` | ❌ exit=127 `sh: su: inaccessible or not found`（SELinux 禁止应用域执行 su） |
| 写 `/data/local/tmp`、`/data/system` | ❌ `Permission denied` |

关键结论：`am` / `cmd` 会校验调用方身份必须是 `com.android.shell`（uid 2000），
模块进程是应用 uid，因此 **Intent 写法对错无关** —— 只能用 `monkey` 这类
以独立身份注入的启动方式，或 `input keyevent` 这类不需要启动界面的命令。


### 11.5 「启动应用」动作的实现与真机验证

coloros-mod 没有「拉起任意应用」的动作，OBack 自行实现：

| 环节 | 实现 | 真机结果 |
|------|------|----------|
| 应用可见性 | `AndroidManifest.xml` 的 `<queries><intent>MAIN/LAUNCHER</intent></queries>` | 不申请 `QUERY_ALL_PACKAGES`；设备 98 个启动入口全部可见 |
| 应用列表 | `core/AppList.kt`：`queryIntentActivities(MAIN+LAUNCHER, MATCH_DEFAULT_ONLY)`，按包名去重、按名称排序 | 两套主题的弹窗都正常列出图标/名称/包名，可搜索 |
| 选中的包名 | `mback_launch_tap` / `_double_tap` / `_press` / `_long_press` 四个字符串配置（走 Provider 的第 3 列 `s`、远端偏好、广播 `EXTRA_TEXT`） | `content query …/mback_launch_tap` → `s=com.oplus.camera` ✓ |
| 拉起方式 | `monkey -p <包名> -c android.intent.category.LAUNCHER 1`（`ObConfig.launchCommand()`） | exit=0，`mFocusedApp=com.oplus.camera/.Camera` ✓ |
| 为什么不用 `am` | `am` / `cmd activity start-activity` 会校验调用方必须是 `com.android.shell`（uid 2000），模块是应用 uid → `Permission Denial: package=com.android.shell does not belong to uid=10235`（exit=255） | 与 §11.4 的结论一致 |

日志证据：

```
I OBack : action=LAUNCH_APP kind=0
I OBack : custom shell action (kind=0 launch=com.oplus.camera): monkey -p com.oplus.camera -c android.intent.category.LAUNCHER 1
I OBack : custom shell action finished (kind=0 launch=com.oplus.camera) exit=0 out=bash arg: -p …
```

### 11.6 「自定义 Shell」的执行身份（v1.6.0）

coloros-mod 没有自定义 shell 功能，因此这一节是 OBack 独有的扩展。

| 身份 | 配置值 | 执行位置 | 真机实测身份 |
| --- | --- | --- | --- |
| 系统 UI 进程 | `0` | ColorOS SystemUI 进程内就地执行（`sh -c`） | `uid=10235(u0_a235)`、`context=u:r:untrusted_app:s0` |
| 用户身份（模块 App） | `1` | 委派到模块 App 进程执行 | `uid=10354(u0_a354)`、`context=u:r:untrusted_app:s0` |
| root 权限 | `2` | 委派到模块 App 进程并经 `su -c` 执行 | `uid=0(root)`、`context=u:r:ksu:s0` |

实现要点：

- 执行器统一放在 `core/ObExec.kt`（`execProcess()` 负责超时与输出截断，
  `executeWithSu()` 依次尝试 `su`、`/system/bin/su`、`/system/xbin/su`、`/debug_ramdisk/su`）。
- 跨进程委派走 `ContentResolver.call(content://io.github.haperwu.oback.settings, "exec", …)`；
  `ObSettingsProvider.call()` 用 `Binder.getCallingUid()` 与 SystemUI 的 uid 比对，
  非 SystemUI 调用一律拒绝并记日志 —— 避免把模块 App 变成公共命令执行器。
- 关键事实：**在 SystemUI 进程里拿不到 `su`**（`/system/bin/su` 在该进程的挂载命名空间里
  不存在，`exec` 返回 `inaccessible or not found`）；而在模块 App 进程里 `su` 可用，
  因此 root 身份必须委派到 App 进程执行，并由用户给 **OBack** 授权。
- 边界：模块 App 被「强制停止」后系统不会为它启动 Provider 进程，
  用户身份 / root 身份会报 `Unknown authority`，打开一次设置页即可恢复。

日志证据：

```
# SystemUI 侧
I OBack : custom shell action (kind=0 identity=root): id; echo host=$(hostname) 2>/dev/null; echo done
I OBack : custom shell action finished (kind=0) exit=0 out=uid=0(root) gid=0(root) groups=0(root) context=u:r:ksu:s0
# 模块 App 侧
I OBack : exec request from systemui: identity=2 cmd=id; echo host=$(hostname) 2>/dev/null; echo done
```

### 11.7 「模块不在后台 → 命令不执行」的定位与修复（v1.6.1）

**现象**：把自定义命令的执行身份设为「root 权限」后，只有在模块 App 处于后台/运行状态
时命令才会执行；模块 App 不在后台时，日志里只有一句失败。

**定位（真机日志）**：

```
W OplusAppStartupManager: prevent start io.github.haperwu.oback,
  cmp ComponentInfo{io.github.haperwu.oback/io.github.haperwu.oback.core.ObSettingsProvider}
  by contentprovider com.android.systemui callingUid 10235, scenePriority = 0
W OBack : custom shell action failed (kind=0): java.lang.IllegalArgumentException:
  Unknown authority io.github.haperwu.oback.settings
```

ColorOS 的 `OplusAppStartupManager` 判定「SystemUI 从后台拉起模块 App」属于禁止场景，
于是 AMS 根本没有为模块 App 启动 Provider 进程 → 委派链路断掉 → 命令不执行。

**修复（v1.6.1）**：

1. **保活前台服务**（`core/ObKeepAliveService.kt`，`foregroundServiceType="specialUse"`）：
   有槽位使用非「系统 UI 进程」身份时启动，让模块 App 进程常驻，Provider 一直在；
   服务被杀后系统按 `START_STICKY` 自动重启。
2. **兜底执行**：委派失败（`Unknown authority` / Provider 返回 null / 无上下文）时，
   记录警告并退回 SystemUI 进程执行 —— 命令一定会跑，只是权限降级。
3. **root 先就地试**：`su` 若在 SystemUI 进程里可用（用户给 SystemUI 也授了 root），
   就地执行，不依赖模块 App。
4. **输出抽干**：修掉 `execProcess()` 在进程退出后没有 join 读取线程导致的
   「只记录到第一段输出」（`echo A; echo B` 只记录 `A`）。

**真机验证**：

```
# 模块 App 存活 + 保活服务运行中（root 身份）
I OBack : custom shell action (kind=0 identity=root): echo A; echo B; id -u; id -Z
I OBack : custom shell action (kind=0): no su in systemui, delegating to module app
I OBack : exec request from systemui: identity=2 cmd=echo A; echo B; id -u; id -Z
I OBack : custom shell action finished (kind=0) exit=0 out=A | B | 0 | u:r:ksu:s0

# 杀掉模块 App 进程后（保活服务被系统重启，pid 7377 → 7823）
I OBack : exec request from systemui: identity=2 cmd=echo A; echo B; id -u; id -Z
I OBack : custom shell action finished (kind=0) exit=0 out=A | B | 0 | u:r:ksu:s0

# 模块 App 被强制停止（最坏情况）→ 兜底
W OBack : custom shell action failed (kind=0): java.lang.IllegalArgumentException: Unknown authority …
W OBack : custom shell action (kind=0): delegation failed, falling back to systemui process
I OBack : custom shell action finished (kind=0) exit=0 out=A | B | 10235 | u:r:platform_app:s0:c512,c768
```

**顺带确认的 SELinux 事实**：SystemUI 进程（`u:r:platform_app`）**不能**读写
`/data/local/tmp`（`ls: /data/local/tmp: Permission denied`、
`sh: can't create …: Permission denied`），需要落盘的自定义命令应放在模块 App 的私有
目录，或改用 root 身份执行。

### §11.8 `am start` 的身份陷阱与原生通道（v1.6.2）

**现象**：用户想在轻触手势条时启动 ColorOS 的语音助手浮窗
`am start -n com.heytap.speechassist/.business.lockscreen.FloatSpeechActivity`，
用应用 uid 执行报 `Permission Denial: package=com.android.shell does not belong to uid=…`，
只能加 `su -c`；而加了 root 又必须依赖模块 App 进程存活（见 §11.7）。

**根因**：`am` 是 `ActivityManagerShellCommand`，它把调用方声明成 **com.android.shell** 这个包，
AMS 会校验「调用包必须属于调用 uid」。模块 App（u0_a354）和 SystemUI（u0_a235）都不是
com.android.shell 的 uid ⇒ 校验失败；root（uid 0）才放行。
但**启动 Activity 本身不需要 root** —— 只要目标 Activity 是 exported 的，任何应用都能启动。

**实现**（`hook/AmStartHelper.kt`）：把命令词法分析后识别 `am start`，解析成 `Intent`，
用当前进程的 `Context.startActivity()` 交给 AMS：

| 支持的参数 | 说明 |
|---|---|
| `-n / --component` | 目标组件 `pkg/cls` |
| `-a / --action` | 动作 |
| `-d / --data` | data URI |
| `-t / --type` | MIME |
| `-c / --category` | 类别 |
| `-e / --es key value` | 字符串 extra |
| `-f flags` / `--user` / `-W` | 标志与用户（`-W` 等仅识别不生效） |

`su -c am start …`、`su -c "am start …"` 会先剥掉 `su`/`-c` 前缀再解析；
解析不出目标或调用失败时返回 false，由调用方回退普通 shell。

**执行顺序**：
1. 「系统 UI 进程」身份 → 直接走原生通道（不需要 root、不需要模块 App）；
2. 「用户身份 / root 身份」→ 先委派给模块 App（尊重用户选择的身份）；
3. 委派失败（ColorOS 拦截后台拉起）→ 退回 SystemUI 进程 → 再走原生通道 ✓。

**真机验证**：

```
# 模块 App 存活 + 用户身份 + su -c am start …
exec request from systemui: identity=1 cmd=su -c am start -n com.heytap.speechassist/…
custom shell action finished (kind=0) exit=0 out=Starting: Intent { cmp=com.heytap.speechassist/… }

# 模块 App 被强制停止（最坏情况）
W OBack : custom shell action failed (kind=0): Unknown authority io.github.haperwu.oback.settings
W OBack : 模块 App 暂时无法被拉起（ColorOS 会拦截后台启动）… 本次退回 SystemUI 进程执行。
W OBack : delegation failed, falling back to systemui process
I OBack : am start executed via ActivityManager: com.heytap.speechassist/com.heytap.speechassist.business.lockscreen.FloatSpeechActivity
```

→ 语音助手浮窗正常拉起，且**不需要 root**、**不依赖模块 App 在后台** ✓

## 12. 触摸区大小可调 + 备份还原（v1.7.0，OBack 独有）

### 12.1 为什么需要「触摸区」

`mback_prevent_touch_through` 的原理是：把 ColorOS 的导航栏窗口变成一个真正的触摸目标
（清掉 `FLAG_NOT_TOUCHABLE` / `FLAG_SLIPPERY`，并给窗口设置 `touchableRegion`）。
coloros-mod 的做法是**固定**的三件事：摘 FLAG_SLIPPERY、插 `GestureBlockSurface` 拦截 View、
裁剪 `touchableRegion`。但在 ColorOS 16 上：

- 手柄 `OplusNavigationHandle` 没有 `onTouchEvent` / `onAttachedToWindow`，手势条事件只走
  `SideGestureDetector` 的输入监听通道，导航栏窗口收不到这批触摸；
- 导航栏窗口在手势模式下带 `FLAG_NOT_TOUCHABLE`、可触摸区域为空。

因此 coloros-mod 的窗口层方案在 ColorOS 16 上不生效。OBack 换成「让导航栏窗口接收触摸 +
指定一块矩形区域」的做法（`hook/NavWindowTouchTargetHooks.kt`），并把那块矩形做成**可配置 +
可视化**：

| 配置 | 含义 | 默认 |
| --- | --- | --- |
| `mback_touch_region_width_px` | 触摸区宽度（px），`0` = 手柄宽 + 2×容差 | `0` |
| `mback_touch_region_height_px` | 触摸区高度（px），`0` = 手柄条高 + 2×容差 | `0` |

- 指示框由 `hook/MBackTouchRegionOverlay.kt` 绘制：半透明红填充 + 红描边 + 白色尺寸文字，
  画在导航栏窗口里（`onTouchEvent` 返回 false，不消费任何触摸）。
- 指示框**只在拖动滑块时出现**（约 4 秒后自动隐藏），不提供常驻开关，避免长期干扰。
- 「自动」的几何与触摸反馈光晕（`MBackRipple`）完全一致：宽 = 手柄宽 + 2×容差、高 = 手柄条高 + 2×容差，
  中心点按手柄在窗口内的位置计算（真机自动值 `408 x 60 px`，与触摸反馈光晕同尺寸）。
- 触摸区以导航栏窗口自身几何居中：`centerX = w/2`、`centerY = h×3/4`
  （手柄的 `getLocationOnScreen` 在 ColorOS 16 上不可靠，实测出现过 `588,0,348,57`）。
- 真机日志：`touch region overlay refreshed: 500 x 80 px @(290,52) rootScreen=(0,2244) rootSize=1080x132`。

### 12.2 备份与还原

- 导出走 SAF（`ACTION_CREATE_DOCUMENT`），不申请存储权限、不乱丢文件；
  JSON 结构 = `{app, formatVersion, moduleVersion, moduleVersionCode, createdAt, settings{…}}`，
  `settings` 里是全部 30 个配置项（`ObConfig.ALL_KEYS`）。
- 导入只接受已知键，并按 `ObConfig.DEFAULTS` 里的类型（Boolean / Int / String）写回；
  导入后 `reloadFromPrefs()` 刷新界面并重新广播给 SystemUI。
- 真机日志：`backup exported to content://com.android.providers.media.documents/document/document%3A54`、
  `backup imported from …: 30 items`。
- 坑：ColorOS 的文件选择器把文件名长度限制在 **20 个字符**（`.json` 不计入），
  超长会红字「已超出输入上限」，模块默认名因此用 `OBack-日期-时间` 的短格式。

