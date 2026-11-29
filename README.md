# OBack

> ColorOS 手势条「mBack」增强模块 —— 轻触返回、按压/双击回桌面、长按自定义动作。
> 基于 **Xposed API 102（libxposed）**，**仅面向 ColorOS**。
>
> 📦 **已收录于 LSPosed 模块仓库**：<https://modules.lsposed.org/module/io.github.haperwu.oback/>

OBack 复刻了参考工程 `coloros-mod` 的 mBack 实现：接管 ColorOS 系统 UI 里的手势条（导航条手柄），
把原本「点手柄=返回、往上滑=回桌面」的交互扩展成可配置的四类动作。

---

## 1. 用途

在 ColorOS 上，手势条（小白条）默认只支持：点按手柄 = 返回、从底部上滑 = 回桌面。
OBack 让手柄支持更贴近魅族 mBack 的交互：

| 手势 | 默认动作 | 说明 |
|------|----------|------|
| 轻触（单击）手势条 | **返回** | 与 coloros-mod 默认行为一致 |
| 双击手势条 | **回桌面** | 双击判定窗口内第二次点按触发 |
| 按压手势条（短按保持后松开） | **回桌面** | 按压判定时长可配 |
| 长按手势条 | **回桌面** | 到达系统长按阈值（500ms）时立即触发 |

所有动作都可在设置页里改（含「不执行」），另有总开关、震动反馈、防误触、调试日志等开关。

设置页提供 **Material 3 / Miuix 双主题引擎**：在「外观 → 设计风格」里一键切换，
界面**即时重绘、无需重启**（见 [§5.1 设计风格双主题引擎](#51-设计风格双主题引擎)）。

---

## 2. 支持环境

| 项目 | 要求 |
|------|------|
| ROM | **ColorOS**（含 ColorOS 15/16 等基于 AOSP 的版本），非 ColorOS 自动跳过安装 Hook，空操作 |
| 框架 | **LSPosed**（Zygisk 版），必须支持 **Xposed API 102** |
| 权限 | Root（LSPosed 本身需要） |
| Android 版本 | minSdk 26（Android 8.0）起；编译/目标 SDK **37**（`compileSdk 37` + `compileSdkMinor 2`；libxposed API 102 的 AAR 元数据要求 compileSdk ≥ 37，Miuix 0.9.5-rc01 要求 minor ≥ 2） |
| 桌面/系统 UI | 仅使用系统 UI 进程（`com.android.systemui`）内的 ColorOS 专有类，不依赖 Launcher |

> 非 ColorOS 设备上，`OplusNavigationHandle` 等类不存在，模块会记录
> `not ColorOS SystemUI: ... not found, hooks skipped` 并保持空操作，**不会崩溃**。

---

## 3. 安装与启用

1. **构建**（见 [§7 构建](#7-构建)）得到正式包 `app/build/outputs/apk/release/app-release.apk`
   （或调试包 `app/build/outputs/apk/debug/app-debug.apk`）。
2. **安装 APK**：
   ```bash
   adb install -r app/build/outputs/apk/release/app-release.apk
   ```
   > ⚠️ **从 1.3.0 之前的 debug 证书包升级**：签名不同，必须先
   > `adb uninstall io.github.haperwu.oback` 再安装；卸载会同时清掉 LSPosed 里该模块的
   > 「启用状态与作用域」（LSPosed 会在卸载时把模块从 `modules_state`/`scope` 表里摘掉），
   > 因此装完要**重新在 LSPosed 里勾选一次**（无管理器时按 §3.1 重新写数据库），
   > 模块设置也会清空，重装后再打开一次设置页即可。
3. **在 LSPosed 中启用**：
   - 打开 LSPosed 管理器 → 「模块」→ 勾选 **OBack**；
   - 进入 OBack 的作用域设置，勾选 **系统 UI（com.android.systemui）** 与 **系统框架（system）**；
   - 作用域默认值已经写在 `app/src/main/resources/META-INF/xposed/scope.list`，模块安装后 LSPosed 会自动带出。
4. **重启作用域进程**（任选其一）：
   ```bash
   adb shell su -c "killall com.android.systemui"   # 重启系统 UI
   adb shell su -c "killall com.android.launcher"   # 需要时重启桌面
   # 或直接重启整机：adb reboot
   ```
5. **确认生效**：
   ```bash
   adb logcat -s OBack
   ```
   正常会看到：
   ```
   OBack: OBack loaded: framework=LSPosed ... api=102 process=com.android.systemui
   OBack: ColorOS SystemUI detected, installing OBack hooks
   ```
6. **打开设置页**：`adb shell am start -n io.github.haperwu.oback/.ui.ConfigActivity`
   （或在 LSPosed 模块列表里点「打开」）。

### 3.1 没有 LSPosed 管理器 App 时怎么启用（真机实测做法）

部分设备上只装了 Zygisk 版 LSPosed 模块、**没有管理器 APK**，此时可以直接改 LSPosed 的配置库：

```bash
ADB="$HOME/android-sdk/platform-tools/adb"
DB=/data/adb/lspd/config/modules_config.db

$ADB shell lspctl stop                       # 停 LSPosed（停后不会自动重启，需重启设备）
$ADB pull $DB /tmp/lspd.db                   # 连同 -wal/-shm 一起 pull 最保险
# 用 python sqlite3 写入：
#   INSERT OR REPLACE INTO modules(module_pkg_name, apk_path)
#     VALUES('io.github.haperwu.oback','<APK 在 /data/app 下的路径>');
#   INSERT OR REPLACE INTO modules_state(module_pkg_name,user_id,enabled,scope_request_blocked)
#     VALUES('io.github.haperwu.oback',0,1,0);
#   INSERT OR REPLACE INTO scope(module_pkg_name,app_pkg_name,user_id)
#     VALUES('io.github.haperwu.oback','com.android.systemui',0);
#   ... 再按同样格式插入 'system' / 'android' 两行
#   然后 PRAGMA wal_checkpoint(TRUNCATE);
$ADB push /tmp/lspd.db $DB
$ADB shell rm -f $DB-wal $DB-shm
$ADB reboot
$ADB shell lspctl status                    # 期望 "Modules: N installed, N enabled user states"
```

> 重新安装/升级 APK 后 `/data/app` 下的路径会变，LSPosed 通常会自动刷新 `modules.apk_path`；
> 若状态显示未启用，重新写一次上表即可。

---

## 4. LSPosed 作用域

| 作用域 | 是否需要 | 原因 |
|--------|----------|------|
| **系统 UI `com.android.systemui`** | ✅ 必需 | 全部 mBack 手势逻辑都在系统 UI 进程内：手柄 `OplusNavigationHandle.handleValidTouchEvent`、导航条窗口 `NavigationBarFrame.dispatchTouchEvent`、导航条可见性 `NavigationBarView.setWindowVisible` |
| **系统框架 `system`（system_server）** | ✅ 建议 | 安装 QuickBack 绕过 `com.android.server.wm.QuickBackInputPolicy.interceptKeyEventToLauncherIfNeed`。**Android 17(SDK 37) 起**系统会吞掉带 `FLAG_FALLBACK` 的 BACK 事件，导致「返回」动作失效；Android 16 上该类不存在，模块会自动跳过（真机日志：`quickback bypass skipped: sdk=36 < 37`） |
| **系统内核 `android`** | 🟡 可选 | 与 `system` 等价，LSPosed 里两个条目都可用；勾哪个都行 |
| 桌面 `com.android.launcher` | ❌ 不需要 | OBack 只处理系统 UI 的手势条，不修改桌面；coloros-mod 的桌面任务栏 mBack（平板）不在本模块范围内 |
| 其它 ColorOS 应用 | ❌ 不需要 | 不涉及 |

> 想省事可以只勾「系统 UI」；但若你的机型是 Android 17+ 且「轻触返回」无效，请补勾「系统框架」。

---

## 5. 配置项

设置页（`io.github.haperwu.oback/.ui.ConfigActivity`）→ 存储于**设备保护存储**的
`SharedPreferences("settings")`（`createDeviceProtectedStorageContext()`，开机前也可读）。

被 Hook 进程（SystemUI）通过**三条通道**读取配置，任何一条可用即可：

| 通道 | 实现 | 特点 |
|------|------|------|
| **框架远端偏好**（首选） | libxposed `XposedInterface.getRemotePreferences("oback_settings")` | 由 LSPosed 框架托管，**不依赖模块 App 进程存活**，ColorOS 拦截后台拉起时依然有效 |
| **ContentProvider** | `content://io.github.haperwu.oback.settings` + ContentObserver（coloros-mod 同款方案） | 备选；ColorOS 的 `OplusAppStartupManager` 会拦截后台拉起模块 App，可能取不到 |
| **显式广播** | `io.github.haperwu.oback.action.CONFIG_CHANGED` → `com.android.systemui` | 改配置后即时推送，毫秒级生效 |

> 真机日志可见三条通道分别打印 `settings refreshed from remote: 11 keys` /
> `settings refreshed from provider` / `settings refreshed from broadcast`。

| 配置 key | 界面名称 | 默认值 | 说明 |
|----------|----------|--------|------|
| `mback_enabled` | 启用 mBack | `true` | **总开关**。关闭后模块完全不接管手势，系统行为与原生一致 |
| `mback_action_tap` | 轻触手势条 | `1` 返回 | 单击动作（0 不执行 / 1 返回 / 2 回桌面 / 3 最近任务 / 4 自定义 Shell / 5 启动应用） |
| `mback_action_double_tap` | 双击手势条 | `2` 回桌面 | 双击动作 |
| `mback_action_press` | 按压手势条 | `2` 回桌面 | 按压（保持后松开）动作 |
| `mback_action_long_press` | 长按手势条 | `2` 回桌面 | 长按动作（到阈值即触发） |
| `mback_double_tap_interval_ms` | 双击判定窗口 | `250` ms | 100~600，步进 50。窗口越短单击越灵敏但更容易误判 |
| `mback_press_threshold_ms` | 按压判定时长 | `200` ms | 80~500，步进 20。小于该时长的点按算「轻触」 |
| `mback_band_padding_dp` | 命中区域容差 | `8` dp | 0~24，步进 2。手势条左右额外允许的容差 |
| `mback_vibrate` | 震动反馈 | `true` | 动作触发时给出触感反馈 |
| `mback_anti_misfire` | 防误触 | `true` | 严格命中区域；多点触控 / 通知栏展开 / 左右边缘侧滑时取消手势 |
| `mback_prevent_touch_through` | 避免触摸穿透 | `true` | 点按手势条时不再穿透到下层界面（详见 §6 第 9 条）；关闭后恢复 ColorOS 原始行为 |
| `mback_ripple_enabled` | 手势条触摸反馈 | `true` | 按住手势条时在条上显示一圈白色光晕（与 coloros-mod 一致，详见 §6 第 11 条） |
| `mback_log` | 调试日志 | `false` | 输出 `OBack` TAG 的详细日志 |
| `mback_cmd_tap` | 轻触 → 自定义命令 | 空 | 当「轻触手势条」动作选 **自定义 Shell** 时执行的 shell 命令 |
| `mback_cmd_double_tap` | 双击 → 自定义命令 | 空 | 同上（双击） |
| `mback_cmd_press` | 按压 → 自定义命令 | 空 | 同上（按压） |
| `mback_cmd_long_press` | 长按 → 自定义命令 | 空 | 同上（长按） |
| `mback_cmd_identity_tap` | 轻触 → 执行身份 | `0` 系统 UI 进程 | 这条自定义命令用什么身份跑（0 系统 UI 进程 / 1 用户身份 / 2 root，详见 §5.2） |
| `mback_cmd_identity_double_tap` | 双击 → 执行身份 | `0` 系统 UI 进程 | 同上（双击） |
| `mback_cmd_identity_press` | 按压 → 执行身份 | `0` 系统 UI 进程 | 同上（按压） |
| `mback_cmd_identity_long_press` | 长按 → 执行身份 | `0` 系统 UI 进程 | 同上（长按） |
| `mback_keep_alive_enabled` | 保持模块在后台运行 | `true` | 需要「用户身份 / root 身份」时启动前台服务，让模块 App 进程常驻，否则 ColorOS 会拦截后台拉起模块、命令执行不了 |
| `mback_launch_tap` | 轻触 → 启动应用 | 空 | 当「轻触手势条」动作选 **启动应用** 时要拉起的应用包名 |
| `mback_launch_double_tap` | 双击 → 启动应用 | 空 | 同上（双击） |
| `mback_launch_press` | 按压 → 启动应用 | 空 | 同上（按压） |
| `mback_launch_long_press` | 长按 → 启动应用 | 空 | 同上（长按） |
| `mback_hide_icon_enabled` | 隐藏 OBack 桌面图标 | `false` | 从桌面与应用抽屉里隐藏 OBack 自己的图标（模块照常工作） |
| `mback_touch_region_width_px` | 触摸区宽度 | `0` 自动 | 「避免触摸穿透」的触摸区宽度（px）。0 = 自动（手势条宽度 + 两侧容差）。见 §5.5 |
| `mback_touch_region_height_px` | 触摸区高度 | `0` 自动 | 触摸区高度（px）。0 = 自动（整个导航栏高度） |
| `oback_theme_style` | 设计风格 | `0` Material 3 | `0` = Material 3（MD3），`1` = Miuix；仅影响设置页外观，见 §5.1 |

> 单击与双击共用一次点按：默认先等待 `mback_double_tap_interval_ms` 确认没有第二下，
> 再执行单击动作；若把双击动作设为「不执行」，单击会立即生效（无延迟）。
> 这也是与 coloros-mod（只有单击+长按）的主要差异点。

### 5.1 设计风格（双主题引擎）

设置页支持两套设计语言，可在**同一页面**里随时切换，**切换后立即重绘，无需重启 App 或 SystemUI**：

| 风格 | 实现 | 组件库 |
|------|------|--------|
| **Material 3** | `androidx.compose.material3` 1.5.0（Material You 动态取色，API 31+） | `Scaffold` / `TopAppBar` / `ListItem` / `FilterChip` / `Switch` / `DropdownMenu` / `Slider` |
| **Miuix** | `top.yukonga.miuix.kmp` 0.9.5-rc01 | `Scaffold` / `SmallTopAppBar` / `SmallTitle` / `SwitchPreference` / `RadioButtonPreference` / `OverlayDropdownPreference` / `SliderPreference` / `Card` |

实现要点：

- 主题状态是普通 Compose 状态（`ObSettingsState.themeStyle`），写在设备保护存储的
  `SharedPreferences("settings")` 里，key = `oback_theme_style`；
- 根 Composable `ObThemeRoot(state)` 按 `themeStyle` 在
  `MaterialTheme { … }` 与 `MiuixTheme(controller = …) { … }` 之间切换，
  两者各自提供完整的 `Scaffold` + 顶栏 + 列表，两套界面是**同构**的（分区、开关、下拉、滑杆一一对应）；
- Miuix 侧用 `RadioButtonPreference` 选风格，MD3 侧用 `FilterChip` 选风格；
- 切换时立刻写盘并通过三条通道下发（`publish()`），**设置项修改也是即时的**；
- 深色模式跟随系统（MD3 用 `isSystemInDarkTheme()` + 动态色，Miuix 用 `ColorSchemeMode.System`）。

> 主题引擎只影响**设置页**（模块 App）的外观；手势功能与 SystemUI 里的 Hook 完全无关，
> 切主题不会影响手势行为。

---

### 5.2 自定义 Shell 动作

四个动作（轻触 / 双击 / 按压 / 长按）除了「不执行 / 返回 / 回桌面 / 最近任务」外，
还多了一个 **「自定义 Shell」** 选项：

1. 在「动作配置」里把对应动作改成 **自定义 Shell**；
2. 该动作下方会出现一个命令输入框，填入要执行的 shell 命令；
3. 输入框下方还有一个 **「执行身份」** 下拉，决定这条命令以什么身份运行（见下）；
4. 手势触发时，命令在 **SystemUI 进程**里以 `sh -c` 执行（10 秒超时，输出截断到
   256 字符并写进 `OBack` 日志）。

#### 执行身份（三种）

| 选项 | 配置值 | 命令在哪里跑 | 实际 uid（真机实测） |
| --- | --- | --- | --- |
| **系统 UI 进程** | `0` | ColorOS 的 SystemUI 进程内就地执行 | `uid=10235(u0_a235)`（ColorOS 16 的 SystemUI **不是** system 用户） |
| **用户身份（模块 App）** | `1` | 委派到模块 App 进程执行 | `uid=10354(u0_a354)`，`context=u:r:untrusted_app:s0` |
| **root 权限** | `2` | 委派到模块 App 进程，经 `su -c` 执行 | `uid=0(root)`，`context=u:r:ksu:s0` |

- 选择 **用户身份 / root** 时，SystemUI 通过 `ContentResolver.call()` 把命令交给模块
  App 的 Provider 执行；Provider 用 `Binder.getCallingUid()` 校验调用方确实是
  SystemUI 才执行，避免被任意应用当成命令执行器。
- 选择 **root** 时，需要在 KernelSU / Magisk 里给 **OBack**（不是给 SystemUI）授予 root
  权限；未授权时日志会明确提示 `su 不可用` 或 KernelSU 的拒绝信息。
- **root 身份会先在 SystemUI 进程里就地试一次 `su`**：如果你也给了 SystemUI root，
  就直接在 SystemUI 里跑；拿不到 `su`（ColorOS 上几乎必然拿不到）才委派给模块 App。
- **命令永远会被执行**：如果委派也失败（例如模块 App 被「强制停止」，系统不再为它
  启动 Provider 进程，报 `Unknown authority`），模块会在日志里说明并**退回 SystemUI
  进程执行**（此时权限降级，但命令不会没跑）。
- 为了让委派稳定可用，模块提供 **「保持模块在后台运行」** 开关（默认开）：只要有
  槽位用了非「系统 UI 进程」的身份，模块就会启动一个前台服务让 App 进程常驻 ——
  否则 ColorOS 的 `OplusAppStartupManager` 会拦截后台拉起模块 App：

  ```
  W OplusAppStartupManager: prevent start io.github.haperwu.oback,
    cmp ComponentInfo{...ObSettingsProvider} by contentprovider com.android.systemui
  ```

  保活服务被系统杀掉后会自动重启（`START_STICKY`），实测「杀掉模块 App 进程后
  命令依然以 root 执行」。
- 因为 root / 用户身份是在模块 App 进程里跑的，它们的权限由 **模块 App** 决定：
  `input keyevent`、`monkey`、`dumpsys` 等系统工具可用；写 `/data/system` 之类仍会被
  SELinux 拒绝（root 身份也不一定能绕过全部 SELinux 限制）。
- 另外注意：SystemUI 进程同样受 SELinux 限制 —— 实测它**不能**读写
  `/data/local/tmp`（`Permission denied`），所以需要落盘的命令建议放在模块 App 的
  私有目录或用 root 身份执行。

#### `am start` 的身份陷阱与「原生通道」

`am start …` 走的是 `ActivityManagerShellCommand`，它把调用方声明成 **com.android.shell**
这个包；而 AMS 会校验「调用包必须属于调用 uid」。于是：

- 在模块 App（`u0_a354`）或 SystemUI（`u0_a235`）里跑 `am start` →
  `Permission Denial: package=com.android.shell does not belong to uid=…`；
- 只有以 **root** 跑（`su -c am start …`）才放行。

但**启动 Activity 本身不需要 root** —— 任何应用都能启动 exported 的 Activity。
所以从 v1.6.2 起，模块会把 `am start …`（含 `su -c am start …` 写法）**解析成 Intent**，
用当前进程的 `Context.startActivity()` 直接交给 AMS：

- 调用方就是当前进程（SystemUI 或模块 App），身份自洽 ✓；
- **不需要 root**；
- **不依赖模块 App 在后台** —— 即使模块 App 被强制停止（最坏情况），
  也会退回到 SystemUI 进程用原生通道把 Activity 拉起来 ✓；
- 支持 `-n/--component`、`-a/--action`、`-d/--data`、`-t/--type`、`-c/--category`、
  `-e/--es key value`、`-f flags`、`--user`；解析不了或调用失败时自动回退普通 shell。

> 如果目标 Activity **不是 exported**（没有 intent-filter 且 exported=false），
> 那还是只能用 root 身份执行 `su -c am start …`。

#### 真机验证过的命令配方（OnePlus PKR110 / ColorOS 16）

```bash
# 启动某个应用 —— 用 monkey，am / cmd 在应用 uid 下会被系统拒绝（见下方排查表）
monkey -p com.oplus.camera -c android.intent.category.LAUNCHER 1
monkey -p com.android.settings -c android.intent.category.LAUNCHER 1

# 回桌面 / 最近任务
input keyevent KEYCODE_HOME
input keyevent KEYCODE_APP_SWITCH

# 静音媒体
media volume --stream 3 --set 0
```

#### 排查表：命令没生效时看日志里的 `out=`

```bash
adb logcat -c
# 触发一次手势，然后：
adb logcat -d -s OBack | grep "custom shell"
```

| 日志特征 | 原因 | 怎么办 |
| --- | --- | --- |
| `exit=255` + `package=com.android.shell does not belong to uid=10235` | `am` 要求调用方是 shell 身份，模块是应用 uid | 改用 `monkey -p <包名> -c android.intent.category.LAUNCHER 1` |
| `exit=255` + `Background activity launch blocked` | 后台启动 Activity 被系统拦 | 同上，或改用不需要启动界面的命令（`input keyevent` 等） |
| `exit=127` + `su: inaccessible or not found` | 在 **系统 UI 进程** 身份下，SELinux 不允许应用域执行 `su` | 改用「用户身份」或「root 权限」执行身份（root 需要给 OBack 授权） |
| `exit=127` + `am: not found` | `PATH` 里没有 `am` | 写绝对路径 `/system/bin/am`（但仍受上一条身份限制） |
| `Permission denied`（写文件） | `system` 用户不能写 `/data/local/tmp`、`/data/system` | 换成系统应用可写路径，或仅做只读/按键操作 |
| `exit=0` 但界面没变化 | 命令本身成功，但 ColorOS 不响应（例如 `KEYCODE_CAMERA` 在桌面被忽略） | 换一种触发方式（例如 `monkey` 启动应用） |

> ⚠️ 该命令运行在所选的执行身份里（系统 UI 进程 = `u0_a235`；用户身份 = 模块 App 的
> `u0_a354`；root = `uid 0`），权限很高，请只填写自己信任的命令。
> 模块**不会**自动提权 —— root 身份需要你在 KernelSU / Magisk 里显式授权给 OBack；
> 模块也**不会**绕过 Android 的后台启动限制 —— 这些限制来自系统策略，不是模块故障。

### 5.3 隐藏 OBack 的桌面图标

打开后，模块 App 会被禁用带 `LAUNCHER` 的 activity-alias（`.ui.ConfigActivityLauncher`），
于是桌面和应用抽屉里不再显示 OBack 的图标。

- 模块照常被 LSPosed 加载，功能不受影响；
- 设置页仍能从 LSPosed 管理器打开（管理器走的是
  `de.robv.android.xposed.category.MODULE_SETTINGS`，对应的是真正的 Activity，不是别名）；
- 关掉开关图标立刻回来；
- **不需要** `com.android.launcher` 作用域，也不需要 Hook 桌面进程。

### 5.4 启动应用（弹窗选择要打开的应用）

动作下拉里选 **启动应用** 后，下面会出现「要启动的应用」一行，点「选择」弹出应用列表
（图标 + 应用名 + 包名，支持按名称/包名搜索），挑一个即可。四个手势（轻触/双击/按压/长按）
各配各的应用。

- **不需要** `QUERY_ALL_PACKAGES` 权限：模块在 `AndroidManifest.xml` 里声明了
  `<queries><intent><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent></queries>`，
  按需查询可见即可拿到全部带桌面图标的应用（真机实测 98 个启动入口全部可见）。
- 启动动作走 **monkey 注入**：
  `monkey -p <包名> -c android.intent.category.LAUNCHER 1`。
  之所以不用 `am start`，是因为模块的 shell 跑在 SystemUI 进程（应用 uid）里，
  `am` / `cmd activity` 会因为「调用方不是 com.android.shell」被系统拒绝（实测 exit=255）。
  详见 §5.2 的排查表。
- 真机日志：`custom shell action finished (kind=0 launch=com.oplus.camera) exit=0`。

### 5.5 触摸区大小（避免穿透的范围）并可视化

「避免触摸穿透」靠的是把导航栏窗口变成一个**真正的触摸目标**：ColorOS 16 的导航栏窗口默认带
`FLAG_NOT_TOUCHABLE` 且可触摸区域为空，点手势条时事件会直接落到下层应用（实测会误触下层的
SeekBar 等控件）。OBack 会清掉这两个标志，并把窗口的 `touchableRegion` 设成手势条附近的一块矩形，
这块矩形就是**触摸区**。

| 配置 | 含义 |
| --- | --- |
| `mback_touch_region_width_px` | 触摸区宽度（px）。`0` = **自动**（手势条宽度 + 命中区域容差） |
| `mback_touch_region_height_px` | 触摸区高度（px）。`0` = **自动**（手势条高度 + 命中区域容差） |

- **自动**的算法与手势条触摸反馈（白色光晕）完全一致：宽 = 手柄宽 + 2×`mback_band_padding_dp`，
  高 = 手柄条高（`mHeight`）+ 2×容差，中心点按手柄在窗口内的位置计算。
  真机实测自动值为 `408 x 60 px`（与手势条触摸反馈白色光晕的尺寸完全一致）。
- **可视化**：拖动滑块调整大小时，屏幕上会立刻画出一个红色方框 + 白色文字（例如 `820 x 40 px`），
  方框就是当前触摸区；松手后约 4 秒自动隐藏（没有常驻开关，避免干扰）。
- **只在拖动时出现，松手立刻隐藏**：设置页拖动滑块时系统里实时画出指示框，
  **手指一松就马上消失**（不用等几秒）。平时正常使用手机时不会出现任何红框。
- **一次测定、长期固定**：「自动」尺寸在首次拿到手势条手柄时量一次就固定下来
  （手柄运行期不会换），不再反复测量；配置也没有变化时不做任何重新下发。
- **位置固定**：触摸区始终贴在导航栏窗口的**底部中间**，滑块只改尺寸、不挪位置
  （例：宽 600 → `600 x 40 px @(240,92)`，宽 900 → `900 x 40 px @(90,92)`，底边始终是 132）。
- 真机日志：`touch region overlay refreshed: 408 x 60 px @(336,72) rootScreen=(0,2244) rootSize=1080x132`。
- 想要完全恢复 ColorOS 原始行为：关掉「避免触摸穿透」即可（此时宽度/高度设置不生效）。

### 5.6 备份与还原（JSON）

设置页「备份与还原」分区有两个按钮：

- **导出配置 (JSON)**：走系统文件选择器（SAF `ACTION_CREATE_DOCUMENT`），自己挑保存位置，
  生成一个 JSON 文档（不需要任何存储权限，也不会往 `/sdcard` 里乱丢文件）。
- **导入配置 (JSON)**：选一个之前导出的 JSON 文件，配置会立刻被覆盖并重新下发到 SystemUI。

JSON 格式（`settings` 里是全部 30 个配置项）：

```json
{
  "app": "OBack",
  "formatVersion": 1,
  "moduleVersion": "1.7.0",
  "moduleVersionCode": 10,
  "createdAt": "2026-11-29T01:08:37",
  "settings": { "mback_enabled": true, "mback_action_tap": 1, "...": "..." }
}
```

- 导入时只认**已知键**，并按默认值的类型（Boolean / Int / String）写回，未知键直接忽略；
  导入后会刷新界面并重新广播给 SystemUI。
- 真机日志：`backup exported to content://com.android.providers.media.documents/document/document%3A54`、
  `backup imported from ...: 30 items`。
- 小提示：ColorOS 的文件选择器把**文件名长度限制在 20 个字符以内**（`.json` 后缀不计入），
  所以模块给出的默认名是 `OBack-日期-时间` 这种短格式；自己改名时也别超过 20 个字符。

## 6. 已知限制

1. **仅 ColorOS**：依赖 `com.oplus.systemui.navigationbar.gesture.sidegesture.*`、
   `com.android.systemui.navigationbar.views.NavigationBarFrame/NavigationBarView` 等 ColorOS 专有类。
   其它 ROM（原生 AOSP、HyperOS、One UI 等）不会安装任何 Hook。
2. **不支持平板任务栏**：coloros-mod 里的平板任务栏 mBack（`TaskbarGestureHooks`）没有移植，
   平板形态下手势条可能不在系统 UI 侧。
3. **Android 16(SDK 36) 与 coloros-mod 的差异**：Android 16 没有
   `com.android.server.wm.QuickBackInputPolicy`，也没有 ColorOS 的输入注入拦截器，
   因此「输入监听通道」「原生注入丢弃」两类 Hook 在 SDK 36 上按需跳过（与 coloros-mod 的 SDK 37 门控一致）。
4. **手势条触摸反馈已移植 coloros-mod 的水波纹浮层**（`MBackSurface`）：
   OBack 用 `hook/MBackRipple.kt` 复刻了同样的实现（往 `NavigationBarFrame` 里插入一个
   `RippleDrawable` 覆盖层），并加了 `mback_ripple_enabled` 开关；
   差异是 coloros-mod 在 `onAttachedToWindow`/`onLayout` 里预创建覆盖层，
   而 ColorOS 16 的 `OplusNavigationHandle` 没有这两个方法，OBack 改为**首次按下时惰性创建**。
5. **coloros-mod 的多任务接管逻辑**（`MBackRecentsHooks` 对 `RecentsTransitionHandler$RecentsController`
   的接管）没有移植：Android 17+ 上从手势返回时系统可能先回到上一个应用。当前用
   「注入 KEYCODE_HOME / KEYCODE_BACK」实现导航，行为接近但不完全等同。
6. **单击动作有 0~600ms 延迟**（默认 250ms），因为需要等待双击窗口。
7. 快速连续拖动手势条（>20dp 位移）会被识别为「取消」，与 coloros-mod 行为一致。
8. **ColorOS 16 上手柄事件来自「输入监听通道」**：真机反查 SystemUI 的 dex 发现
   `OplusNavigationHandle` 是纯自绘 View（**没有** `onTouchEvent`、也没有 `onAttachedToWindow`），
   其 `handleValidTouchEvent` 的唯一调用点在 `SideGestureDetector$$ExternalSyntheticLambda1.f$1.run()`
   → `SideGestureDetector.onMotionEventImpl(MotionEvent)` 的输入监听链路上。
   因此在**未开启防穿透**时，**View 派发通道**（`NavigationBarFrame.dispatchTouchEvent`，
   coloros-mod 的 WINDOW 通道）收不到手柄事件（真机日志里 source 始终是 `HANDLE`）。
   开启「避免触摸穿透」后导航栏窗口变成真实触摸目标，**两条通道同时收到同一笔触摸**
   （source 会同时出现 `HANDLE` 与 `WINDOW`），模块按 80ms 时间窗去重，保证动作只触发一次。
9. **「避免触摸穿透」（`mback_prevent_touch_through`，默认开启）**：
   ColorOS 手势模式下导航栏窗口带 `FLAG_NOT_TOUCHABLE` 且**可触摸区域为空**，
   所以点按手势条时触摸会直接落到下层应用（ColorOS 自身行为，非模块引入）。
   OBack 复刻 coloros-mod 的「避免手势区域点击穿透」思路，并针对 Android 16 做了适配：
   1) 清掉导航栏窗口的 `FLAG_NOT_TOUCHABLE` 与 `FLAG_SLIPPERY`；
   2) Hook `com.android.systemui.navigationbar.views.NavigationBar` 的
      `mOnComputeInternalInsetsListener`（`NavigationBar$$ExternalSyntheticLambda10`），
      在 `onComputeInternalInsets` 里把 `ViewTreeObserver.InternalInsetsInfo` 的
      `touchableRegion`（Android 16 已移除 `setTouchableRegion(...)`，改为直接写 `Region` 字段）
      与 `mTouchableInsets` 改成手势条区域；
   3) 导航栏窗口因此成为真实触摸目标，点按手势条不再落到下层应用，
      同时系统的「上滑回桌面」与模块的四类手势都保持正常。
   > 实测：开启后下层 Activity 完全收不到手势条上的 `DOWN/UP`；
   > 关闭该开关（或总开关）后立刻恢复 ColorOS 原始行为。
10. **配置页的滑杆会被手势点按改动**：点按落在设置页 `SeekBar` 上会改变数值
    （点按位置 → progress）。做手势测试时请**回到桌面再测**，不要在设置页上测；
    开启「避免触摸穿透」后该现象也会消失。
11. **手势条触摸反馈（`mback_ripple_enabled`，默认开启）**：按住手势条时，
    会在手势条上显示一圈白色光晕（coloros-mod 的 `GestureHooks.MBackSurface`）。
    - 实现：在手柄所在的 `NavigationBarFrame` 里插入一个透明 View，
      用 `RippleDrawable`（白色遮罩、圆角 1000px、`argb(64,255,255,255)`）画出胶囊形光晕；
    - 覆盖层尺寸 = 手柄宽度/高度 + 两侧 `mback_band_padding_dp` 容差，
      位置与 coloros-mod 一致（按 `mHeight` / `mHandleBottom` 字段计算）；
    - 松手后延迟 280ms 隐藏，让涟漪自然淡出；
    - 关闭该开关即可恢复为「只有震动、没有光晕」的表现。
12. 配置读取失败（三种通道都拿不到）时退回内置默认值，最多约 5 秒后重试。

---

## 7. 构建

```bash
# 需要 JDK 17 及以上（实测 JDK 25 也能构建）与 Android SDK
#   平台：platforms;android-37.2（Miuix 0.9.5-rc01 要求 compileSdkMinor ≥ 2）
export JAVA_HOME=/path/to/jdk-21
export ANDROID_HOME=$HOME/android-sdk
export ANDROID_SDK_ROOT=$HOME/android-sdk

cd oback
./gradlew :app:assembleDebug        # 调试包
./gradlew :app:assembleRelease      # 正式发布包
```

产物：

| 变体 | 产物路径 | 大小 |
|------|----------|------|
| debug | `app/build/outputs/apk/debug/app-debug.apk` | ~3.5 MB |
| **release** | `app/build/outputs/apk/release/app-release.apk` | ~11 MB（未混淆，便于复现与二次修改） |

> 备注：AGP 9.x 已内置 Kotlin 支持，**不需要**再声明 `org.jetbrains.kotlin.android` 插件
> （coloros-mod 同样只声明了 compose 插件）；字节码目标由 `compileOptions`（Java 17）决定。
> 因为要用到 Compose 编译器插件，构建脚本额外声明了
> `org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21` + `org.jetbrains.kotlin.plugin.compose:2.4.21`
> （Miuix 0.9.5-rc01 由 Kotlin 2.4.21 编译，AGP 9.1 内置的 Kotlin 2.2.10 读不到它的元数据）。

> **只有 JRE 没有 JDK 的主机**（部分精简发行版）：用 `./tools/setup_jdk.sh` 准备一份
> 免 root 的完整 JDK（下载 RPM → 解包到 `/tmp/jdk25root`），脚本结束会打印可直接
> 使用的 `JAVA_HOME`。

**签名**：发布包默认读取工程根目录的 `signing.properties`（模板见 `signing.properties.example`）：

```properties
storeFile=/absolute/path/to/keystore.jks
storePassword=***
keyAlias=oback
keyPassword=***
```

### 1.3.0 正式发布包的签名信息

本仓库 Release 里的 `oback-1.3.0-release.apk` 使用**自签证书**签名（不再使用 AGP 的
`CN=Android Debug` 证书）：

| 项 | 值 |
|----|----|
| Subject | `CN=OBack, OU=OBack Project, O=HaperWu, L=Hangzhou, ST=Zhejiang, C=CN` |
| 算法 | SHA384withRSA / RSA 4096 位 |
| 有效期 | 10000 天（至 2053 年） |
| 证书 SHA-256 | `a155e336e9987120dfc0302a487e33fe7a5e0e23de8eb65bfefe2beb2b23a390` |
| 别名 | `oback` |

> ⚠️ **升级安装**：签名与之前用 debug 证书打出来的包不同，**必须先卸载再装**
> （`adb uninstall io.github.haperwu.oback`；模块的设置会随之清除，重新打开设置页即可）。
> 之后再升级请继续使用同一份密钥（本机备份：`~/oback-signing-backup/`），
> 否则系统会因签名不一致拒绝覆盖安装。

自签证书示例（与上面保持一致）：

```bash
keytool -genkeypair -v -keystore oback-release.jks -storetype PKCS12 -alias oback \
        -keyalg RSA -keysize 4096 -validity 10000 \
        -dname "CN=OBack, OU=OBack Project, O=HaperWu, L=Hangzhou, ST=Zhejiang, C=CN"
```

未提供 `signing.properties` 时自动回退到 **AGP 内置 debug 证书**（自签证书 CN=Android Debug），
产出的 release 包**已签名、可直接安装**，但仅适合自测；对外发布请自备签名。
> ⚠️ 用自签证书覆盖安装 debug 包会因签名不一致失败，需先卸载旧版本
> （`adb uninstall io.github.haperwu.oback`）再装。
>
> `signing.properties` 与 `*.jks` 已被 `.gitignore` 排除，**不要提交到仓库**。

---

## 8. 测试方法

```bash
export PATH=$HOME/android-sdk/platform-tools:$PATH

# 0) 唤醒屏幕（屏幕休眠时不会有触摸事件）
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard

# 1) 打开详细日志（设置页勾选「调试日志」，或直接改设备上的配置）
adb logcat -c
adb logcat -s OBack &

# 2) 重载 SystemUI 让 Hook 重新安装（约 12 秒恢复，比重启整机快）
adb shell killall com.android.systemui

# 3) 在**桌面**（不要在设置页）触发手势
#    手柄坐标示例：屏幕 1080x2376，手柄在 x≈540, y≈2340
adb shell input tap 540 2340                      # 轻触 → BACK
adb shell input tap 540 2340 && adb shell input tap 540 2340   # 双击 → HOME
adb shell input swipe 540 2340 540 2340 250       # 按压 250ms → 按压动作
adb shell input swipe 540 2340 540 2340 900       # 长按 900ms → 长按动作
adb shell input swipe 540 2340 540 2200 200       # 上滑 >20dp → 取消，不触发动作

# 4) 关闭总开关后重复上述操作 → 系统原生行为恢复，不应有 "action=" 日志
#    （注意：改配置前先 `adb shell am start -n io.github.haperwu.oback/.ui.ConfigActivity`
#      把模块 App 拉起来，否则 ColorOS 会拦截后台拉起 Provider，content query 会失败）

# 5) 稳定性检查
adb shell killall com.android.systemui
adb logcat -d -s OBack AndroidRuntime | grep -i "fatal\|exception"

# 6) 双主题切换验证（设置页）
adb shell am start -n io.github.haperwu.oback/.ui.ConfigActivity
#    在「外观 → 设计风格」点 Miuix → 界面应立即变成 Miuix 风格（无需重启）
#    再点 Material 3 → 立即切回
#    主题持久化验证：
adb shell content query --uri content://io.github.haperwu.oback.settings/oback_theme_style
#    期望 Row: 0 k=oback_theme_style, v=1   （1=Miuix, 0=MD3）
```

真机实测日志（OnePlus PKR110 / ColorOS 16 / Android 16 / LSPosed 2.2.1 / API 102）：

```
D OBack: down source=HANDLE handle=OplusNavigationHandle
I OBack: up source=HANDLE duration=0 gestureDown=... cancelled=false long=false
I OBack: action=BACK kind=0                       # 单击 → 返回
I OBack: key injected: 4                           # KEYCODE_BACK
I OBack: classify duration=250 pressThreshold=200 longPressTimeout=400
I OBack: action=HOME kind=2                       # 按压 250ms → 回桌面
I OBack: key injected: 3                           # KEYCODE_HOME
I OBack: double tap                                # 双击
I OBack: action=HOME kind=1                       # 双击 → 回桌面
I OBack: action=HOME kind=3                       # 长按（到阈值即触发）
```

模块加载与 Hook 安装日志：

```
I OBack: OBack loaded: framework=LSPosed version=2.2.1 api=102 process=com.android.systemui
I OBack: ColorOS SystemUI detected, installing OBack hooks
I OBack: hook ok: mback.handle.handleValidTouchEvent
I OBack: hook ok: mback.window.dispatchTouchEvent
I OBack: hook ok: mback.nav.setWindowVisible
I OBack: sdk=36: monitor/injector hooks not needed
I OBack: settings refreshed from remote: 11 keys
```

---

## 9. 风险说明

- 本模块**注入系统 UI 进程**并劫持手势条事件，属于高敏感度修改；错误的 Hook 可能导致
  系统 UI 卡顿、无法解锁或开机循环。所有 Hook 都包在 `try/catch` 中并使用
  `ExceptionMode.PROTECTIVE`，异常时自动放行原方法；Hook 安装失败只写日志。
- 建议在 LSPosed 中**先只勾系统 UI**测试，确认稳定后再加系统框架作用域。
- 出现异常时：关闭模块总开关 → 重启 `com.android.systemui` → 如仍异常，禁用 LSPosed 模块并重启。
- 升级 ColorOS 大版本后，ColorOS 专有类/方法可能改名，模块会记录「hook 失败」日志并保持空操作，
  此时需要更新适配（见 `docs/coloros-mod-mback-analysis.md`）。
- 本模块与 coloros-mod 的 mBack 功能**不要同时启用**，否则会出现两次动作冲突。
- ColorOS 会把手势条区域的触摸**透传**给下层应用（真机已验证，与模块开关无关）。
  如果你在手势条正下方有可点击的内容（例如输入框、滑杆），点手柄时可能会同时点到它 ——
  这是系统行为，不是模块 bug。
- 模块在系统 UI 进程里运行，会与 ColorOS 自身的「点手柄返回」竞争：模块接管时原生返回被抑制
  （`handleValidTouchEvent` 被吞掉），关掉总开关即恢复原生。

---

10. **自定义 Shell 命令**：命令在 SystemUI 进程（`system` 用户）中执行，权限很高；
    请只写自己信任的命令，并注意 SELinux 会拦掉大部分写文件操作。
11. **隐藏桌面图标**：启用后 OBack 图标从桌面消失，只能从 LSPosed 管理器进设置页；
    重装 APK 后系统会复位组件状态，模块会在下次启动时自动按配置恢复。

## 10. 目录结构

```
oback/
├── build.gradle                 # 根构建脚本（与 coloros-mod 对齐）
├── settings.gradle              # 仓库与模块声明
├── gradle.properties
├── gradlew / gradlew.bat / gradle/wrapper/
├── signing.properties.example
├── README.md / CHANGELOG.md / LICENSE
├── docs/
│   └── coloros-mod-mback-analysis.md   # coloros-mod 的 mBack Hook 点分析
└── app/
    ├── build.gradle
    ├── proguard-rules.pro
    └── src/main/
        ├── AndroidManifest.xml
        ├── java/io/github/haperwu/oback/
        │   ├── OBackModule.kt          # 模块入口（Xposed API 102）
        │   ├── OBackApplication.kt     # 模块 App 侧：向框架下发远端配置
        │   ├── core/                   # 日志、配置、Provider、反射工具、远端设置、主题常量
        │   │   ├── ObTheme.kt          # 主题样式常量（MD3 / Miuix）与配置 key
        │   │   ├── ObLauncherIcon.kt   # 隐藏 / 显示 OBack 自己的桌面图标（禁用 LAUNCHER 别名）
        │   │   ├── ObBackup.kt         # 配置备份 / 还原（JSON 导出与导入）
        │   ├── hook/                   # Hook 安装、手势状态机、防触摸穿透、触摸反馈、自定义命令
        │   │   ├── MBackRipple.kt      # 手势条触摸反馈（复刻 coloros-mod 的 MBackSurface）
        │   │   ├── ShellRunner.kt      # 自定义 Shell 动作执行器（sh -c，10 秒超时）
        │   │   ├── MBackTouchRegionOverlay.kt # 触摸区指示框（红框 + 尺寸文字）
        │   └── ui/                     # 配置界面（Compose 双主题）
        │       ├── ConfigActivity.kt   # ComponentActivity + setContent { ObThemeRoot(state) }
        │       ├── ThemeEngine.kt      # 主题根：MaterialTheme ↔ MiuixTheme 分发
        │       ├── ObSettingsState.kt  # 配置状态模型（Compose State ↔ SharedPreferences）
        │       ├── BackupActions.kt    # SAF 导入导出启动器（导出 / 导入 JSON）
        │       ├── md3/Md3SettingsScreen.kt    # Material 3 版界面
        │       └── miuix/MiuixSettingsScreen.kt # Miuix 版界面
        ├── res/                       # 资源（字符串/主题/图标；界面布局由 Compose 生成）
        └── resources/META-INF/xposed/  # Xposed 模块描述文件
```

---

## 11. 与 coloros-mod 的差异（API 102 适配说明）

| 差异点 | coloros-mod | OBack | 原因 |
|--------|-------------|-------|------|
| Xposed 接入 | 自带 `XposedHelpers/XposedBridge` 兼容层（基于 libxposed API 102） | 直接使用 libxposed API 102（`XposedModule` + `XposedInterface.hook().intercept()`） | 代码更少、更贴近官方 API；行为等价 |
| 动作模型 | 单击 + 长按 | 单击 + 双击 + 按压 + 长按 | 任务要求 |
| 配置 UI | Compose + COUI | **Compose 双主题**：Material 3（`material3` 1.5.0）+ Miuix（`miuix` 0.9.5-rc01），设置页可即时切换 | 同为 Compose 技术栈；Miuix 无 COUI 依赖，Material You 动态取色体验更好 |
| 配置下发 | 仅 ContentProvider（`content://…settings`） | **框架远端偏好**（`getRemotePreferences`）+ ContentProvider + 显式广播 三通道 | ColorOS 的 `OplusAppStartupManager` 会拦截后台拉起模块 App，Provider 通道在真机上取不到值 |
| 水波纹浮层 | 有（`MBackSurface`） | 有（`hook/MBackRipple.kt`，惰性创建 + 可开关） | 视觉反馈保持一致；创建时机不同以适配 ColorOS 16 缺少 `onAttachedToWindow` 的手柄 |
| 多任务接管 | 有（`MBackRecentsHooks`，SDK≥37） | 无 | 依赖 Android 17 内部实现，风险高；用注入按键替代 |
| 平板任务栏 | 有 | 无 | 手机优先 |
| 防触摸穿透 | ①摘导航栏窗口 `FLAG_SLIPPERY` ②插入 `GestureBlockSurface` 拦截 View ③`OnComputeInternalInsetsListener` 裁剪 `touchableRegion` | ①清 `FLAG_NOT_TOUCHABLE`+`FLAG_SLIPPERY` ②`NavigationBar` 的 `mOnComputeInternalInsetsListener` 写 `InternalInsetsInfo.touchableRegion`（Android 16 已无 setter，直接写 `Region` 字段） | 同一思路（让导航栏窗口成为真实触摸目标），但适配 Android 16 的 insets API，且不向系统 UI 插入自定义 View |
| 双通道去重 | 靠 claim 机制（downTime 精确匹配） | claim + 80ms downTime 时间窗 | Android 16 两条通道的 downTime 可能相差 1~2ms |
| 自定义 Shell | 无 | 有（`hook/ShellRunner.kt`，4 个手势各一条命令，10s 超时、输出截断 256 字符） | 增强功能 |
| 触摸区大小可调 | 无 | 有（`mback_touch_region_width_px/height_px`，并有可视化指示框） | coloros-mod 的防穿透范围是固定的，OBack 允许按 px 调整 |
| 配置备份 / 还原 | 无 | 有（SAF 导出 / 导入 JSON，30 个配置项全量） | 增强功能 |
| 自定义 Shell 执行身份 | 无 | 有（系统 UI 进程 / 用户身份 / root 三选一；用户与 root 身份经 Provider 委派到模块 App 进程执行，Provider 用 `Binder.getCallingUid()` 校验调用方） | SystemUI 进程里拿不到 `su`（挂载命名空间 + SELinux），root 必须委派到 App 进程 |
| 启动应用 | 无 | 有（设置页弹窗选应用 → `monkey -p <包名> -c android.intent.category.LAUNCHER 1`） | 增强功能；`am` 在应用 uid 下会被系统拒绝，故用 monkey 注入 |
| 编译/目标 SDK | 37 | 37（`compileSdk 37` + `compileSdkMinor 2`） | libxposed api/service 102.0.0 的 AAR 元数据要求 compileSdk ≥ 37；Miuix 0.9.5-rc01 要求 `compileSdkMinor ≥ 2`（SDK 平台目录名 `android-37.2`） |
| Kotlin 插件 | AGP 9 内置 Kotlin（仅声明 compose 插件） | AGP 9 内置 Kotlin + 显式 `kotlin-gradle-plugin 2.4.21` + compose 插件 2.4.21 | Miuix 0.9.5-rc01 由 Kotlin 2.4.21 编译，AGP 9.1 内置的 Kotlin 2.2.10 无法读取其元数据 |

Hook 点本身（类名、方法名、时机、参数、判定阈值）与 coloros-mod **保持一致**，
详细对照见 [`docs/coloros-mod-mback-analysis.md`](docs/coloros-mod-mback-analysis.md)。
行为差异只来自系统版本：ColorOS 16(SDK 36) 上未开启防穿透时只有手柄通道
（`OplusNavigationHandle.handleValidTouchEvent`）能收到手柄事件，
coloros-mod 的派发通道（`NavigationBarFrame.dispatchTouchEvent`）同样收不到；
开启防穿透后导航栏窗口变成真实触摸目标，两条通道都会收到事件，
模块按 80ms 时间窗去重，保证一次手势只触发一个动作。

---

## 12. 许可

MIT，见 [LICENSE](LICENSE)。本工程为独立实现，参考工程 coloros-mod 为 MIT 协议
（Copyright (c) 2026 Rikumi Yu），未复制其源码。

---

## 发布校验信息

| 版本 | APK SHA-256 | 签名证书 SHA-256 |
|------|--------------|------------------|
| 1.4.0 | `c5bb17fe12749218d966986a85a567c574cb3a84ca5f05fedb9afc00a0ad211f` | `a155e336e9987120dfc0302a487e33fe7a5e0e23de8eb65bfefe2beb2b23a390` |
| 1.3.0 | `83764d52c617cb30cd44b51b1a902c7c7c12081d0e6ad89deac6ce4719c0bad4` | `a155e336e9987120dfc0302a487e33fe7a5e0e23de8eb65bfefe2beb2b23a390` |

> 1.3.0 起使用正式自签证书（RSA-4096 / SHA384withRSA）；1.3.0 与 1.4.0 签名一致，可直接覆盖升级。

模块仓库条目：<https://modules.lsposed.org/module/io.github.haperwu.oback/>
模块仓库源码镜像：<https://github.com/Xposed-Modules-Repo/io.github.haperwu.oback>
