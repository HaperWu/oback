# Changelog

所有 notable 的变更记录在此文件。

## [1.7.4] - 2026-11-29

### 修复
- **平时用机不再冒出红框**：Provider 通道把「空字符串」配置项读成了数字 0，
  与框架远端偏好通道的字符串 `""` 混型，导致每 5 秒轮询都被判定成「配置变了」，
  指示框就反复自己出现。现在按配置项声明类型取值（字符串项即使为空也保留为字符串），
  再加上类型归一化比较，配置没变就完全不触发监听者。
- **指示框只在拖动时出现，松手立刻隐藏**：新增内部开关 `mback_overlay_show`，
  设置页拖动滑块时置 true、手时置 false；模块收到 false 就立即隐藏指示框
  （此前有 4 秒延迟），且隐藏操作统一 post 到主线程执行。

### 改进
- 「自动」尺寸的缓存键加入实测宽高：只有手柄尺寸真的变了才重新测量，
  避免早期取到未布局好的值后被永久固定。

### 真机验证（OnePlus PKR110 / ColorOS 16 / SDK 36 / LSPosed 2.2.1 / API 102）
- 空闲 16~22 秒：`touch region overlay refreshed` 出现 **0 次**；
  配置日志为 `settings reloaded from remote: 31 keys`（不再有 `refreshed` 假变更）。
- 拖动宽度滑块：指示框出现且尺寸实时更新（780 → 820 px，高度自动 60 px）；
  **松手后不到 1 秒红框消失**（底部红色像素 3204 → 0）。
- 手势回归：轻触 → BACK、长按 → HOME、上滑取消，均正常；crash buffer 无记录。

## [1.7.3] - 2026-11-29

### 修复
- **不再每 5 秒做一次「假变更」检测**：框架远端偏好通道返回的是 Boolean，
  ContentProvider 通道返回的是 0/1 的 Int，之前直接用 `!=` 比较会让两种类型来回顶替，
  于是每 5 秒轮询都被判定成「配置变了」，触摸区指示框就会反复自己冒出来。
  现在比较前先做类型归一化，配置没变就只记 `settings reloaded`，不会触发监听者。
- **「自动」尺寸一次测定后固定**：手势条尺寸（手柄宽/高 + 命中区域容差）在首次量到时
  缓存下来（手柄实例或容差变化时才重新量），不再每次刷新都重新测量。

### 真机验证（OnePlus PKR110 / ColorOS 16 / SDK 36）
- 静置 22 秒：`touch region overlay refreshed` 出现 **0 次**（修复前 8 次）；
  配置日志变为 `settings reloaded from remote: 30 keys`（不再有 `refreshed`）。
- 手势回归：轻触 → BACK、长按 → HOME，均正常。

## [1.7.2] - 2026-11-29

### 变更
- **触摸区位置固定在底部中间**：拖动滑块只改变触摸区的宽/高，不再改变它的位置 ——
  触摸区始终贴在导航栏窗口底部正中（水平居中，底边对齐导航栏下沿）。

### 真机验证（OnePlus PKR110 / ColorOS 16 / SDK 36）
- 宽 600 / 高 40：`touch region overlay refreshed: 600 x 40 px @(240,92)`（底边 92+40=132 ✓）
- 宽 900 / 高 40：`touch region overlay refreshed: 900 x 40 px @(90,92)`（底边仍为 132 ✓，水平仍居中 ✓）
- 手势回归：轻触 → BACK、长按 → HOME、上滑取消，均正常；`logcat -b crash` 无记录。

## [1.7.1] - 2026-11-29

### 变更
- **触摸区指示框只在调整滑块时显示**：去掉「常驻显示指示框」开关（冗余），
  指示框统一在拖动滑块时出现、约 4 秒后自动隐藏。
- **「自动」= 手势条大小 + 命中区域容差**：宽度与高度都改为按手柄实际尺寸 +
  `mback_band_padding_dp` 容差计算（与手势条触摸反馈白色光晕同一套几何），
  不再是「高度 = 整个导航栏高度」。真机自动值：`380 x 40 px`。
- 触摸区指示框与触摸反馈光晕共用同一套位置算法，自定义宽/高时仍以手势条为中心。

### 真机验证（OnePlus PKR110 / ColorOS 16 / SDK 36 / LSPosed 2.2.1）
- 拖动「触摸区宽度」滑块：`touch region overlay refreshed: 800 x 40 px @(140,79)` → `820 x 40 px @(130,79)`，
  拖动过程中屏幕下方实时显示红框与尺寸文字，松手后自动消失。
- 自动模式下：`touch region overlay refreshed: 408 x 60 px @(336,72)`；轻触手势条仍能触发 BACK。

## [1.7.0] - 2026-11-29

### 新增
- **触摸区大小可调（px）**：`mback_touch_region_width_px` / `mback_touch_region_height_px`
  （`0` = 自动），可精确指定「避免触摸穿透」时导航栏窗口接收触摸的矩形范围。
- **触摸区可视化**：调整宽度/高度时屏幕上立刻画出红色指示框 + 尺寸文字
  （如 `500 x 80 px @(290,52)`）；新增开关 `mback_touch_region_overlay` 可让指示框常驻显示。
- **配置备份与还原（JSON）**：设置页新增「备份与还原」分区，导出走系统文件选择器（SAF），
  生成含全部 30 个配置项的 JSON；导入时只认已知键并按类型写回，随后自动下发到 SystemUI。

### 修复
- 触摸区指示框改为在导航栏窗口里按「手势条水平居中、贴近底部」计算（手柄 `getLocationOnScreen`
  在 ColorOS 16 上不可靠，曾算出偏左的位置）。
- 指示框的增删改切回主线程执行，修复 `ViewRootImpl$CalledFromWrongThreadException`。
- 指示框的「常驻」由配置决定，不再因为「临时显示 4 秒」而自动消失。
- 备份文件名缩短为 `OBack-日期-时间`（ColorOS 文件选择器限 20 字符，过长会报「已超出输入上限」）。

### 真机验证（OnePlus PKR110 / ColorOS 16 / SDK 36 / LSPosed 2.2.1）
- `touch region overlay refreshed: 500 x 80 px @(290,52) rootScreen=(0,2244) rootSize=1080x132`，
  截图中红框正好框住手势条；自定义触摸区下轻触 → BACK、长按 → HOME 均正常，WINDOW 通道
  也能收到事件（说明导航栏窗口确实成了触摸目标）。
- 备份往返：`backup exported to content://com.android.providers.media.documents/document/document%3A54`
  → 设备上生成 `OBack-261129-0108.json`（1161 字节，30 个配置项）→ 改配置后再导入 →
  `backup imported from ...: 30 items`，配置与指示框一起恢复。

## [1.6.2] - 2026-11-28

### 新增
- **`am start` 原生通道**（`hook/AmStartHelper.kt`）：把 `am start …`（兼容 `su -c am start …`
  写法）解析成 `Intent`，用当前进程的 `Context.startActivity()` 直接交给 AMS。
  - 解决 `am` CLI 的身份陷阱：`am start` 会把调用方声明成 com.android.shell，
    AMS 校验「调用包必须属于调用 uid」，所以在模块 App / SystemUI 里跑会报
    `Permission Denial: package=com.android.shell does not belong to uid=…`，
    只有 root 才能放行；而「启动 exported Activity」本身不需要 root。
  - 好处：启动类命令**不再需要 root**，也**不再依赖模块 App 在后台**。
  - 支持 `-n/--component`、`-a/--action`、`-d/--data`、`-t/--type`、`-c/--category`、
    `-e/--es key value`、`-f flags`、`--user`；解析或调用失败自动回退普通 shell。

### 改进
- 委派失败（ColorOS 拦截后台拉起模块 App）时，日志明确提示
  「请打开一次 OBack 设置页，或在 ColorOS『自启动管理』里允许 OBack」。

### 真机验证（OnePlus PKR110 / ColorOS 16 / SDK 36 / KernelSU）
- 模块 App **存活** + 用户身份 + `su -c am start -n com.heytap.speechassist/.business.lockscreen.FloatSpeechActivity`
  → 委派到模块 App 以 root 执行 → `exit=0 out=Starting: Intent { cmp=com.heytap.speechassist/… }` ✓
- 模块 App **被强制停止**（最坏情况）→ 委派报 `Unknown authority` → 退回 SystemUI 进程
  → `am start executed via ActivityManager: com.heytap.speechassist/com.heytap.speechassist.business.lockscreen.FloatSpeechActivity`
  → 语音助手浮窗正常拉起 ✓（**不需要 root**）。

## [1.6.1] - 2026-11-28

### 修复
- **「模块不在后台 → shell 命令不执行」**：ColorOS 的 `OplusAppStartupManager` 会拦截
  「从后台拉起模块 App」（`prevent start io.github.haperwu.oback … by contentprovider
  com.android.systemui`），于是 Provider 起不来 → 报 `Unknown authority` → 命令根本没跑。
  - 新增 **保活前台服务** `core/ObKeepAliveService.kt`：只要有手势槽位使用
    「用户身份 / root 身份」，模块就启动一个前台服务让 App 进程常驻；服务被杀后系统
    会自动重启（`START_STICKY`）。实测「杀掉模块 App 进程 → 命令仍以 root 执行」。
  - 新增配置项 `mback_keep_alive_enabled`（默认 `true`）+ 设置页开关与运行状态提示。
  - **兜底**：委派失败时不再静默失败，而是打日志说明并**退回 SystemUI 进程执行**，
    保证「命令一定会被执行」（只是权限降级）。
- **命令输出只记录到第一段**：`execProcess()` 在进程退出后没有等读取线程把管道抽干，
  `echo A; echo B` 只会记录到 `A`。现在会 `join` 读取线程后再取结果，输出完整。
- 日志里的多行输出压平成一行（`A | B | 10235`），方便 `grep`。

### 变更
- root 身份会**先在 SystemUI 进程里就地试一次 `su`**（如果你也给了 SystemUI root，
  就不必依赖模块 App）；拿不到才委派给模块 App 进程。
- 执行身份下拉的说明同步更新（新增保活服务相关文案，中英文）。

## [1.6.0] - 2026-11-28

### 新增
- **自定义 Shell 的「执行身份」选择**：四个手势槽位各自可选择这条命令以哪种身份运行：
  - `0` **系统 UI 进程** —— 在 ColorOS SystemUI 进程内就地执行（默认，行为与 1.5.0 一致）；
  - `1` **用户身份（模块 App）** —— 委派到模块 App 进程执行；
  - `2` **root 权限** —— 委派到模块 App 进程并经 `su -c` 执行（需在 KernelSU/Magisk 给 OBack 授权）。
- 配套配置项 `mback_cmd_identity_tap` / `_double_tap` / `_press` / `_long_press`（默认 `0`）。
- 设置页在自定义命令输入框下方新增「执行身份」下拉（MD3 `DropdownRow` / Miuix `OverlayDropdownPreference`）。
- 新增 `core/ObExec.kt`：统一的命令执行器（超时 10 秒、输出截断 256 字符、`su` 候选路径探测）。
- `ObSettingsProvider` 新增 `call("exec", …)` 通道：用 `Binder.getCallingUid()` 校验调用方
  确实是 SystemUI 才执行，避免被任意应用当成命令执行器。

### 真机验证（OnePlus PKR110 / ColorOS 16 / SDK 36 / KernelSU）
- 系统 UI 进程身份：`uid=10235(u0_a235)`（ColorOS 16 的 SystemUI 不是 system 用户）。
- 用户身份：`uid=10354(u0_a354) groups=…,9997(everybody) context=u:r:untrusted_app:s0`。
- root 身份：`uid=0(root) gid=0(root) groups=0(root) context=u:r:ksu:s0` ✅。
- App 侧日志 `exec request from systemui: identity=2 cmd=…`，SystemUI 侧
  `custom shell action finished (kind=0) exit=0 out=uid=0(root) …`。
- 两套主题的「执行身份」下拉都渲染正常（截图）。
- 已知边界：模块 App 被「强制停止」后系统不会为它启动 Provider 进程，
  用户身份 / root 身份会报 `Unknown authority`，打开一次设置页即可恢复。

### 变更
- `mback_cmd_*` 的提示文案改为「命令会以所选身份执行」；排查表补充 root 身份的授权指引。

## [1.5.0] - 2026-11-28

### 新增
- **「启动应用」动作**：四个手势（轻触/双击/按压/长按）都可选「启动应用」，
  设置页弹窗列出所有带桌面图标的应用（图标 + 名称 + 包名，可搜索），选中后手势触发即拉起该应用。
- 应用列表可见性用 manifest 的 `<queries><intent>MAIN/LAUNCHER</intent></queries>`，
  **不需要** `QUERY_ALL_PACKAGES` 权限（真机实测 98 个启动入口全部可见）。
- 启动实现走 `monkey -p <包名> -c android.intent.category.LAUNCHER 1`
  （`am` / `cmd activity` 在应用 uid 下会被系统拒绝：`package=com.android.shell does not belong to uid=…`）。
- 两套主题都新增了应用选择弹窗：MD3 用 `AlertDialog`，Miuix 用 `Dialog` + `Card` + `TextField` 搜索框。

### 修复
- manifest 的 `<queries>` 漏写 MAIN/LAUNCHER intent，导致只能看到 4 个系统应用；补齐后恢复正常。

### 真机验证
- 选「相机」→ 轻触手势条 → `custom shell action finished (kind=0 launch=com.oplus.camera) exit=0`，
  `mFocusedApp=com.oplus.camera/.Camera`，相机界面已打开（附截图）。
- 应用搜索可用（`camera` → 相机；`netflix` → Netflix）。
- MD3 与 Miuix 两套界面的选择器都验证过（截图）。

## [1.4.0] - 2026-11-28

### 新增
- **自定义 Shell 动作**：轻触 / 双击 / 按压 / 长按四个动作新增「自定义 Shell」选项，
  配套 `mback_cmd_tap` / `mback_cmd_double_tap` / `mback_cmd_press` / `mback_cmd_long_press`
  四个配置项。命令在 SystemUI 进程里以 `sh -c` 执行（10 秒超时，输出截断 256 字符）。
- **隐藏 OBack 自己的桌面图标**（`mback_hide_icon_enabled`，默认关闭）：
  禁用带 `LAUNCHER` 的 activity-alias，桌面 / 应用抽屉不再显示 OBack 图标，
  模块照常工作、设置页仍可从 LSPosed 管理器打开。**不需要** `com.android.launcher` 作用域。
- 主题切换行按参考稿重做：MD3 用「图标 + 界面风格 + 选择应用的界面风格 + 当前值」，
  Miuix 用 `OverlayDropdownPreference` + startAction 图标。
- 新增矢量图标 `res/drawable/ic_style_theme.xml`。

### 变更
- 设置下发通道扩展为「数值 + 字符串」两类（`EXTRA_KEYS` / `EXTRA_TEXT`），
  ContentProvider 增加第三列 `s` 以传递字符串配置。
- 模块作用域收敛为 `com.android.systemui` + `system` + `android`（不再需要 launcher）。
- 版本号 1.4.0（versionCode 5），`module.prop` 同步。

### 修复
- `ObSettingsClient` 只在配置内容真正变化时才回调监听者，修掉 5 秒轮询导致的
  回调风暴（日志里每 5 秒一条「config changed」）。
- 手势条触摸反馈的日志改为打印计算尺寸（原先首次按下未 layout 时显示 0x0）。

### 真机验证（OnePlus PKR110 / ColorOS 16 / Android 16 / LSPosed 2.2.1 / API 102）
- 自定义 Shell：`action=CUSTOM kind=0` → `custom shell action finished (kind=0) exit=141 out=uid=10235(u0_a235) ...`。
- 隐藏图标：`dumpsys package io.github.haperwu.oback` → `disabledComponents: io.github.haperwu.oback.ui.ConfigActivityLauncher`；
  关闭后该行消失，日志 `launcher icon shown` / `launcher icon hidden`。
- `MODULE_SETTINGS` 意图在图标隐藏状态下仍可正常启动设置页。

## [1.3.0] - 2026-11-28

### 新增

- **手势条触摸反馈**（配置项 `mback_ripple_enabled`，默认开启）：按住手势条时在条上
  显示一圈白色光晕，复刻 coloros-mod 的 `GestureHooks.MBackSurface`：
  - 新增 `hook/MBackRipple.kt`：
    1. 在手柄所在的 `FrameLayout`（ColorOS 16 上实测就是 `NavigationBarFrame`）
       里以 index 0 插入一个透明 View；
    2. 背景用 `RippleDrawable`（白色 `GradientDrawable` 遮罩、圆角 1000px、
       颜色 `argb(64,255,255,255)`），按下手柄时 `setHotspot` + `setPressed(true)`；
    3. 覆盖层尺寸 = 手柄宽高 + 两侧 `mback_band_padding_dp` 容差，
       位置按 `mHeight` / `mHandleBottom` 字段计算（与 coloros-mod 一致）；
    4. 松手后延迟 280ms 隐藏，让涟漪自然淡出。
  - 覆盖层用 `View.setTag(R.id.oback_ripple_surface, …)` 保存，
    不依赖 Xposed 辅助 API；所有操作都有异常保护，失败只记日志。
- 配置页新增「手势条触摸反馈」开关（Material 3 与 Miuix 两套界面同步）。

### 变更

- 版本号：`versionCode 3 → 4`，`versionName 1.2.0 → 1.3.0`（`module.prop` 同步）。
- **发布包改用正式自签证书**：新增 `oback-release.jks`（RSA 4096 / SHA384withRSA，
  Subject `CN=OBack, OU=OBack Project, O=HaperWu, L=Hangzhou, ST=Zhejiang, C=CN`，
  证书 SHA-256 `a155e336e9987120dfc0302a487e33fe7a5e0e23de8eb65bfefe2beb2b23a390`），
  release 与 debug 变体统一使用该证书；密钥与 `signing.properties` 不入库。
  > ⚠️ 签名与之前的 debug 证书包不同，**升级需先卸载旧版**。
- README 与分析文档更新：水波纹浮层由「未实现」改为「已移植」，
  补充 ColorOS 16 上覆盖层宿主的实测结论。

### 真机验证（OnePlus PKR110 / ColorOS 16 / Android 16 / LSPosed 2.2.1 / API 102）

- 日志：`ripple shown host=NavigationBarFrame size=408x60 at (336,75)`，
  覆盖层宿主确认为 `NavigationBarFrame`。
- 截图对比：未触摸时手势条为纯白条；按住时手势条周围出现半透明白色胶囊光晕
  （手势条中心像素 RGB 由 `(2,4,19)` 变为 `(55,56,68)`，差异区域与预测矩形一致）。
- 关闭 `mback_ripple_enabled` 后再按住：**像素差为 0**，且不再打印 `ripple shown`。
- 四类手势全部照常：单击 → `action=BACK kind=0`；按压 250ms → `action=HOME kind=2`；
  长按 900ms → `action=HOME kind=3`；上滑 → `gesture cancelled by swipe`。
- SystemUI 无崩溃（`logcat -b crash` 无 OBack/SystemUI 记录）。
- 正式自签证书包同样复测通过：模块在 LSPosed 中正常加载（`OBack loaded: framework=LSPosed
  version=2.2.1 api=102` + 10 条 `hook ok`），单击 `action=BACK kind=0`、按压 251ms
  `action=HOME kind=2`、长按 `action=HOME kind=3`、上滑 `gesture cancelled by swipe`，
  涟漪像素差与 debug 证书包一致（bbox `(36,39,444,96)`、最大通道差 53）。

## [1.2.0] - 2026-11-28

### 新增

- **MD3 / Miuix 双主题引擎**：设置页新增「外观 → 设计风格」，可在
  **Material 3**（`androidx.compose.material3` 1.5.0，含 Material You 动态取色）与
  **Miuix**（`top.yukonga.miuix.kmp` 0.9.5-rc01）之间切换，**切换后立即重绘，无需重启**。
  - 新增 `core/ObTheme.kt`（主题常量与配置 key `oback_theme_style`）；
  - 新增 `ui/ThemeEngine.kt`（根 Composable：按状态在 `MaterialTheme` 与 `MiuixTheme` 间分发）；
  - 新增 `ui/ObSettingsState.kt`（配置状态模型，Compose State ↔ SharedPreferences 双向同步）；
  - 新增 `ui/md3/Md3SettingsScreen.kt` 与 `ui/miuix/MiuixSettingsScreen.kt`
    （两套**同构**界面：外观 / 总开关 / 动作配置 / 参数 / 关于）。
  - `ui/ConfigActivity.kt` 改写为 `ComponentActivity + setContent { ObThemeRoot(state) }`。
- **正式发布包**：`./gradlew :app:assembleRelease` 产出已签名的
  `app/build/outputs/apk/release/app-release.apk`（无 `signing.properties` 时使用 AGP 内置
  debug 证书，保证产物可安装；对外发布请自备签名）。

### 变更

- 配置界面从 **AppCompat 视图**全面迁移到 **Compose**（与 coloros-mod 同技术栈），
  删除 `res/layout/activity_config.xml`，移除 `androidx.appcompat` 依赖。
- 构建脚本：显式声明 `kotlin-gradle-plugin 2.4.21` + `org.jetbrains.kotlin.plugin.compose 2.4.21`，
  `compileSdk 37` + `compileSdkMinor 2`（Miuix 0.9.5-rc01 的 AAR 元数据要求 minor ≥ 2）。
- 版本号：`versionCode 2 → 3`，`versionName 1.1.0 → 1.2.0`。

### 修复

- 修复 Kotlin 2.4 新增严格检查导致的编译失败：
  `core/ObSettingsProvider.kt` 的 `bundle.get(...)` 改为显式类型实参
  （`arrayOf<Any>(k, ObConfig.toInt(v))`），消除 `TYPE_INTERSECTION_AS_REIFIED_ERROR`。
- 修复设置状态类的属性 setter 与 `setXxx()` 函数重名导致的
  `Platform declaration clash`（统一改为 `updateXxx()`）。

### 真机验证（OnePlus PKR110 / ColorOS 16 / Android 16 / LSPosed 2.2.1 / API 102）

- release 包安装成功，模块被 LSPosed 正常加载，**全部 Hook 安装成功**：
  `hook ok: mback.handle.handleValidTouchEvent` / `mback.window.dispatchTouchEvent` /
  `mback.nav.setWindowVisible` / `mback.navwindow.*` / `mback.navbar.onComputeInternalInsets`。
- 设置页 MD3 渲染正常；点「Miuix」后**立即**切换为 Miuix 风格（截图验证，无需重启）。
- Miuix 的 `OverlayDropdownPreference` 弹层正常（圆角弹层 + dim 背景），选中后
  `content query` 校验 `mback_action_tap=3`；「恢复默认设置」后恢复为
  `oback_theme_style=0` / `mback_action_tap=1` / `mback_enabled=1`。
- 手势功能未受 UI 改版影响：`action=HOME kind=2`（按压 250ms）、`action=HOME kind=3`（长按 900ms）。

## [1.1.0] - 2026-11-28

### 新增

- **「避免触摸穿透」**（配置项 `mback_prevent_touch_through`，默认开启），对应 coloros-mod 的
  「避免手势区域点击穿透」：
  - 新增 `hook/NavWindowTouchTargetHooks.kt`：
    1. Hook `WindowManagerImpl.addView` / `WindowManagerGlobal.updateViewLayout`，
       清掉导航栏窗口的 `FLAG_NOT_TOUCHABLE`（0x20）与 `FLAG_SLIPPERY`（0x20000000）；
    2. Hook `NavigationBarView.setSlippery` / `OplusNavigationBarView.updateSlippery`，
       在原生重新设置窗口属性后再次清除并用 `updateViewLayout` 下发；
    3. Hook `com.android.systemui.navigationbar.views.NavigationBar` 的
       `mOnComputeInternalInsetsListener`（`NavigationBar$$ExternalSyntheticLambda10`），
       在 `onComputeInternalInsets` 中把 `ViewTreeObserver.InternalInsetsInfo` 的
       `touchableRegion`（Android 16 已移除 setter，直接改写 `Region` 字段）与
       `mTouchableInsets` 设为手势条区域。
  - 效果：导航栏窗口成为真实触摸目标，点按手势条不再穿透到下层应用；
    系统的「上滑回桌面」与模块的四类手势都保持正常。
- 配置页新增「避免触摸穿透」开关（中英文文案同步更新）。

### 修复

- 修复同一次触摸同时从 **HANDLE（输入监听）** 与 **WINDOW（视图派发）** 两条通道进入时
  动作被触发两次的问题（两条通道的 downTime 可能相差 1~2ms）：
  新增 80ms downTime 时间窗去重 + 最近一次手势 downTime 记忆。
- 修复导航栏 insets 回调高频触发时日志刷屏的问题（触摸区域日志按值去重）。

### 真机验证（OnePlus PKR110 / ColorOS 16 / Android 16 / LSPosed 2.2.1 / API 102）

- 开启防穿透：下层 Activity **完全收不到**手势条上的 `DOWN/UP`；
  关闭防穿透：立刻恢复 ColorOS 原始穿透行为（无需重启 SystemUI，改配置即时生效）。
- 四类手势实测：单击 → `action=BACK kind=0`；双击 → `action=HOME kind=1`；
  按压 250ms → `action=HOME kind=2`；长按 900ms → `action=HOME kind=3`；每次只触发一个动作。
- 原生「上滑回桌面」在开启防穿透后依旧可用（焦点由应用切到 Launcher）。
- 总开关关闭后不产生任何 `action=` 日志。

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

[1.4.0]: https://github.com/HaperWu/oback/compare/v1.3.0...v1.4.0
[1.3.0]: https://github.com/HaperWu/oback/releases/tag/v1.3.0
[1.2.0]: https://github.com/HaperWu/oback/releases/tag/v1.2.0
[1.1.0]: https://github.com/HaperWu/oback/releases/tag/v1.1.0
[1.0.0]: https://github.com/HaperWu/oback/releases/tag/v1.0.0
