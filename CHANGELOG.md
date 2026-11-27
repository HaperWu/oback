# Changelog

所有 notable 的变更记录在此文件。

## [1.0.0] - 2026-11-27

首个公开版本。

### 新增

- 复刻 coloros-mod 的 mBack Hook 点，改为直接基于 libxposed **Xposed API 102** 实现：
  - `com.oplus.systemui.navigationbar.gesture.sidegesture.OplusNavigationHandle#handleValidTouchEvent`
    （ColorOS 原生手柄通道，接管后跳过原生实现）
  - `com.android.systemui.navigationbar.views.NavigationBarFrame#dispatchTouchEvent`
    （导航条窗口触摸流观察）
  - `com.android.systemui.navigationbar.views.NavigationBarView#setWindowVisible`
    （导航条可见性跟踪）
  - `com.oplus.systemui.navigationbar.gesture.sidegesture.SideGestureDetector#onMotionEventImpl`
    （Android 17+ 输入监听通道）
  - `com.oplus.systemui.navigationbar.gesture.OplusInputInjector#injectMotionEvent`
    （Android 17+ 丢弃已被消费的原生注入）
  - `com.android.server.wm.QuickBackInputPolicy#interceptKeyEventToLauncherIfNeed`
    （Android 17+ QuickBack 绕过）
- 四类可配置动作：轻触 / 双击 / 按压 / 长按，支持「不执行 / 返回 / 回桌面 / 最近任务」。
- 总开关 `mback_enabled`，默认开启；关闭后模块完全不接管手势。
- 震动反馈、防误触、调试日志开关。
- 双击判定窗口、按压判定时长、命中区域容差三项参数可调。
- 独立配置 Activity（原生 AppCompat 界面），配置持久化在设备保护存储的
  `SharedPreferences("settings")`，并通过**三条通道**下发给被 Hook 进程：
  框架远端偏好（`getRemotePreferences`）、导出的 ContentProvider、显式广播。
  （ColorOS 的 `OplusAppStartupManager` 会拦截后台拉起模块 App，
  只用 ContentProvider 会在真机上取不到配置 —— 已实测。）
- 日志 TAG 固定为 `OBack`，输出初始化、Hook 安装成功/失败、动作触发等关键信息。
- 非 ColorOS 环境自动跳过全部 Hook（空操作）。

### 真机验证（OnePlus PKR110 / ColorOS 16 / Android 16 / LSPosed 2.2.1 / API 102）

- 三个 SystemUI Hook 全部安装成功：
  `hook ok: mback.handle.handleValidTouchEvent` / `mback.window.dispatchTouchEvent` / `mback.nav.setWindowVisible`。
- 四类手势全部按配置生效：
  单击 → `action=BACK kind=0`、双击 → `action=HOME kind=1`、
  按压 252ms → `action=HOME kind=2`、长按 → `action=HOME kind=3`、上滑 >20dp → 取消不触发。
- 关闭总开关后不再产生任何动作，系统行为与原生一致；SystemUI 无崩溃。
- 反查 SystemUI dex 确认：ColorOS 16 上手柄事件走
  `SideGestureDetector.onMotionEventImpl` 输入监听通道，
  `NavigationBarFrame.dispatchTouchEvent` 收不到手柄事件（coloros-mod 同样如此）。
- 手势区触摸会穿透到下层应用 —— 对照实验证明这是 ColorOS 固有行为，与模块无关。

### 已知限制

- 不支持平板任务栏 mBack、coloros-mod 的水波纹浮层与多任务接管逻辑。
- 编译/目标 SDK 为 37（与 coloros-mod 一致；libxposed AAR 元数据要求 compileSdk ≥ 37）。

[1.0.0]: https://github.com/HaperWu/oback/releases/tag/v1.0.0
