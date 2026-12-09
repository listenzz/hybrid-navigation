# Changelog

## 5.6.0

### 破坏性变更

- 移除页面选项 `backInteractive`（及原生 `hbd_backInteractive` / `AwesomeFragment.isBackInteractive()`），返回拦截与禁用统一收敛到 `useBeforeRemove`（仅禁用系统返回时使用 `{ actions: ['back'] }`）；iOS 横屏页面仍默认屏蔽边缘侧滑手势，Android 根页退出由宿主 `handleBackPressed()` 或 `BackHandler` 控制。

### 修复

- **iOS**：对齐所有退场返回场景（`pop`、`popTo`、`popToRoot`、`dismiss`、`closeSelf` 及交互式侧滑返回）的生命周期时序，确保 `NavigationResult`（`onResult`）与退场页 `destroyed` 先于下层页面恢复 `visible`（含嵌套容器与展开抽屉菜单），与 Android 保持一致并避免结果回调与 `useVisibleEffect` 竞态。
- **iOS**：在 `HBDNavigationController` 中改用独立的 `UIScreenEdgePanGestureRecognizer` 承接返回拦截手势（适配 RTL 布局方向，并与系统侧滑返回互斥生效），避免拦截态下系统侧滑手势失败导致底层滚动、拖拽或 React Native 触摸误触发。

## 5.5.0

### 破坏性变更

- 收敛公开 API 边界与导出白名单：
  - `Navigation` 仅保留应用级全局方法与底层 `dispatch`；移除已废弃的 `Navigation.result()`，并将原 `Navigation` 上按 `sceneId` 转发的页面级方法（`setResult`、`isStackRoot`、`currentTab`、`isSceneCovered`、`getSceneState`、`addLifecycleListener`、`addBeforeRemoveListener`、`findSceneIdByModuleName`、`updateOptions`、`updateTabBar`、`setTabItem`、`setMenuInteractive`）统一收敛至 `Navigator`（新增 `navigator.currentTab()`、`navigator.isCovered()`、`navigator.addLifecycleListener()`、`navigator.addBeforeRemoveListener()`，页面外通过 `Navigator.of(sceneId)` 或 `Navigator.find(moduleName)` 调用）。
  - 主入口 `index.ts` 移除 `export *`，改为显式白名单导出，不再暴露内部 `*RouteHandler`、`NavigationContext`、`isTargetLocateIn` 等实现类与辅助函数。
  - 移除 `withNavigationItem` 与 `RouteConfig.lazy`：`Navigation.registerComponent` 默认按需懒加载，静态页面配置统一通过第三个参数 `{ options }` 传入。
  - 移除 `RESULT_BLOCK` / `HBDResultBlock` 与 `NavigationResult` `blocked` 分支的冗余 `code`（`cancel.code` 收窄为 `0`），移除 `Route.requestCode` 内部请求码，移除 `BarStyleLightContent` / `BarStyleDarkContent` 常量（直接使用 `'light-content' | 'dark-content'`）。
- 统一 `switchTab` 参数协议为 `to: number | string`，移除冗余字段 `tabKey`；`navigator.switchTab` 不再为拦截器 `params.from` 额外发起 `currentTab()` 原生往返，统一传递发起页 `moduleName`。
- 统一 `push` / `pop` 与 `closeSelf` 的遮挡及边界契约：发起页被呈现层或非活跃容器分支遮挡时 `push` / `pop` 返回 `covered`，在栈根页面调用 `pop()` 返回 `invalid_action`。
- 移除 `Navigation.routeGraph()`，请改用 `Navigation.navigationSnapshot().layers`。
- 移除 `NavigationSnapshot.topologyVersion`，根布局变化监听与校验统一使用 `rootGeneration`。
- 移除 `navigator.hideModal()` 及 `'hideModal'` 分发动作，统一改用 `navigator.dismiss()` 与 `navigator.closeSelf()`；`useSceneExitHandler` 收紧为仅由 `closeSelf()` 触发。
- 移除 `DefaultOptions.prewarmPush` 与 `NavigationItem.prewarmPush` 及对应的离屏首帧预热机制。
- 移除 `navigator.pushLayout`、`navigator.presentLayout` 与 `navigator.showModalLayout`。
- 移除 Android 无调用方的 `AwesomeFragment.definesPresentationContext` / `setDefinesPresentationContext` 嵌套呈现逻辑。
- `router.open()` 并发策略由串行排队改为 latest-wins：新发起且匹配有效路由、未被拦截的路由跳转会自动 supersede 较早的未完成跳转（返回 `code: 'superseded'`），避免拦截器内重入调用死锁；无效路径不会打断进行中的跳转。

### 新增与修复

- 新增 `useSceneVisible()`，基于 `useSyncExternalStore` 布尔选择器订阅当前场景是否处于 `visible` 状态，仅在可见性布尔值变化时触发重渲染。
- 离开守卫与退场规划收口为原生单一事实来源：双端新增 `planRemoval`（通过各 `Navigator` 扩展点规划受影响页面与真实关闭动作）与双位原生返回拦截策略 `setBeforeRemovePolicy(sceneId, interceptPop, interceptDismiss)`，移除 JS 侧对内置容器移除逻辑的双份镜像实现；修复仅配置 `{ actions: ['pop'] | ['dismiss'] }` 时未开启原生返回拦截以及同场景多监听器放行串联问题；挂载 `useSceneExitHandler` 的页面现自动承接 Android 物理返回键播放退场动画。
- 加固双端命令队列、查询就绪与手势/容器边界：
  - iOS 集中封装转场等待重试并修复 `closeSelf -> pop` 转场中立即返回 `not_ready`、`Alert.alert` 回调内 `dismiss()` 误判 `presentedOnly` 与 `setRoot` 超时恢复问题，同时将 `HBDNavigationController` 侧滑返回从私有选择器 `handleNavigationTransition:` 迁回公开的 `interactivePopGestureRecognizer.delegate`。
  - Android `NavigationCommandQueue` 通过 `LifecycleEventObserver` 订阅 `ON_START` 驱动队列并在 `STARTED && !isStateSaved()` 时出队执行（避免后台出队占用执行槽与 `onStart()` 早于状态跃迁空转），`installRootFragment` 按 `sceneId` 校验回调，为双端 `setRoot` 补齐超时恢复与 `rootGeneration` 拦截，并修复原生根接入在未调用 JS `setRoot` 时查询 Promise 永久挂起的问题。
  - 修复双端在 `stack > drawer > [tabs, menu]` 等复合容器下从子叶页（如抽屉 `Menu`）调用 `push` 后结果回传丢失的问题。
- 对齐双端底层一致性：消除 Android `ScreenNavigator.primaryFragment` 跨层跳跃并统一双端分层主页面解析；修复 Android `GlobalStyle.inflateStyle` 字段残留并在 `setDefaultOptions` 时同步更新已挂载的 `ReactTabBarFragment`；iOS `endRegisterReactModule` 补发被注册阶段抑制的待发射 `visible` 状态；Android `ReactSurfaceCleanup` 改为有界 4 线程池并深拷贝缓存根布局。
- 修复 `SceneExitHandler` 在不可关闭的根页面误播退场动画、`LeaveGuardHandler` 原生返回丢失 `from` 与多层容器次级页面 `action` 误报、以及 `ResultEventHandler` 在原生未传数据时 `data` 可能为 `undefined` 的问题。
- 修复通过受管 `showModal` 实现离开守卫确认后调用 `event.proceed()` 时，底层页面在弹窗关闭到下一个确认弹窗打开或退栈之间的跨层间隙误闪 `visible` 与误触发 `useVisibleEffect` 的问题，并对齐 Android `SceneLifecycleStateMachine` 的 `VISIBLE` 派发时序使其晚于 `onResult`（与 iOS 一致）。
- 修复双端命令队列与根布局生命周期缺陷：Android 派发超时计时器改为仅在进入 `STARTED` 实际执行导航时启动（避免应用退到后台或系统弹窗期间误超时）且派发前校验是否有排队中的 `setRoot`；iOS `setRoot` 拆旧层级前先广播 `willSetRoot` 并递归标记旧页面 `destroyed`（防止登出切根时旧根页闪现 `visible` 触发 `useVisibleEffect`），修复原生根接入 `viewHierarchyReady` 无法就绪与 Reload 后残留原生根误就绪问题。
- 修复双端 `NavigatorRegistry` 按类缓存布局导致自定义子类导航器（如继承 `TabNavigator`）串改内置容器布局名的问题，改为在实例上直接标记 `layout`（Android `ARG_LAYOUT` / iOS `hbd_layout`）并收紧内置导航器 `handles` 匹配。
- 对齐双端弹窗、抽屉与手势语义：修复 Android `OverFullScreen` 弹窗无视显式 `statusBarStyle` / `statusBarHidden` / `navigationBarHiddenAndroid` 与 `Garden.updateOptions` 状态栏刷新早于选项写入的问题；iOS 抽屉 `openMenu` / `closeMenu` / `toggleMenu` 改为等待动画结束后结算 Promise 并移除 `isIphoneX` 状态栏特判；iOS `HBDNavigationController` 侧滑手势检查按栈顶容器解析当前活跃页面。
- 简化 Android `Parameters.mergeOptions` 为直接递归合并 `Bundle`（移除 `Bundle <-> JavaOnlyMap` 往返转换）与 `PresentationDelegate` 委托实现。
- 对齐双端 `OverFullScreen` 弹窗（`showModal`）生命周期：下层受管页面在弹窗覆盖期间进入 `invisible`（且覆盖期间下层新增或切换的页面不误发 `visible`），关闭后恢复 `visible` 与方向；原生或 RN `<Modal>` 等非受管弹层不影响受管页面生命周期；修复 iOS `present` 忽略 `animatedTransition: false`、多层弹窗结果覆盖、无动画退栈清理及 Android 从外部 Activity 返回同步 `RESUMED` 可见态等问题。

## 5.4.0

### 新增

- 新增页面级 `NavigationItem.prewarmPush`，支持按页显式开启或关闭 `push` 首帧预热，未设置时继承全局 `DefaultOptions.prewarmPush`。

## 5.3.0

### 破坏性变更

- 页面可见性统一使用场景生命周期。将 `navigator.visibility` 改为 `navigator.lifecycleState`，将页面和全局可见性监听分别迁移到 `Navigation.addLifecycleListener` 和 `Navigation.addGlobalLifecycleListener`。组件内可用 `useSceneState() === 'visible'` 判断可见性。
- 布局类型别名 `BuildInLayout` 改用 `BuiltInLayout`。

### 新增与修复

- 页面可通过 `useBeforeRemove` 拦截离开操作，包括原生返回。确认后调用 `event.proceed()` 继续原动作。多页退栈会从栈顶依次检查守卫。
- `navigator.closeSelf({ result })` 支持关闭当前场景并回传结果。自绘弹层可用 `useSceneExitHandler` 注册退场动画。iOS 和 Android 均在弹层退场完成后派发结果。
- `Navigation.navigationSnapshot()` 返回当前路由和分层布局，`Navigation.isSceneCovered(sceneId)` 可查询指定场景是否被遮挡。Tab 支持按 key 切换和更新。
- 新增 `prewarmPush` 选项，可为有动画的同向全屏 push 预热首帧，默认关闭。
- 新增 `DefaultOptions.injectInitialMetrics`，默认关闭。开启后，iOS 和 Android 可向符合条件的全屏 React 页面提供首帧安全区 `initialMetrics`，并保留调用方显式传入的值。

## 5.0.0

### 破坏性变更

- **TurboModule 与单 Host 收敛**：移除独立 `NativeGarden` 模块（样式接口并入 `HBDNativeNavigation`，共 2 个 TurboModule）；聚焦单主窗口 / 单主 Activity 的单 Host 串行命令队列架构；移除 `onSwitchTab`、`navigator.state` / `setParams`、自定义 React TabBar 与旧版多 Host API。
- **强类型 Promise 与结构化结果**：所有导航命令统一返回 `Promise<DispatchResult>`（`{ ok, code, message? }`）；`push` / `present` / `showModal` 及布局变体统一返回判别联合 `NavigationResult<T>`（`ok` / `cancel` / `blocked`）。
- **多订阅制与 `setRoot` 选项化**：`Navigation.setInterceptor` / `setRootLayoutUpdateListener` 升级为 `addInterceptor` / `addRootLayoutUpdateListener` 并返回 `NavigationSubscription`；`router.addInterceptor` 同步返回 `NavigationSubscription`；`Navigation.setRoot` 第二个参数改为 `{ stickyAndroid?: boolean }`。
- **三态屏幕方向**：移除 `forceScreenLandscape`，改为 `orientation: 'portrait' | 'landscape' | 'auto'`，支持运行时动态切换；iOS `AppDelegate` 旋转入口迁移至 `[[HBDOrientationCoordinator shared] supportedInterfaceOrientationsForWindow:window]`。
- **强类型路由与布局**：支持通过声明合并 `NavigationParamList` 与 `CustomLayoutMap` 开启强类型路由和自定义容器校验；`Screen` 改为分布式联合，`Layout` 收紧为 `BuiltInLayout | CustomLayout`。
- **iOS 公开符号前缀与头文件治理**：公开符号统一补齐 `HBD` / `hbd_` 前缀，移除遗留 `RCTBridge *bridge` 属性，并在 podspec 中隐藏内部头文件。

### 新增

- **Scene Lifecycle FSM**：双端原生基类（`HBDViewController` / `HybridFragment`）统一驱动原生内部六态门控，对外通过 `onSceneStateChange` 广播四态生命周期（`created` / `visible` / `invisible` / `destroyed`），覆盖 React 与原生页面，新增 `useSceneState()`、`Navigation.getSceneState()`、`addLifecycleListener()` 与 `addGlobalLifecycleListener()`。
- **Navigator 样式便捷方法**：新增 `navigator.updateOptions`、`navigator.updateTabBar`、`navigator.setTabItem` 与 `navigator.setMenuInteractive`。
- **按需懒加载注册**：`Navigation.registerComponent` 支持 `{ options, lazy }` 跳过启动期组件求值。

### 修复与现代化

- **命令队列与 Reload 健壮性**：修复 Android 后台超时后命令幽灵执行、二次 Reload 未清理缓存布局、`ReactFragment` 进程恢复后未补挂载 Surface 的问题；修复 iOS Bridgeless 下 `RCTBridgeWillReloadNotification` 失效与 `invalidate` 取消语义；新 `setRoot` 入队自动 supersede 其前未执行的 `dispatch`。
- **双端契约对齐**：修复 Android `popTo` 忽略容器 `sceneId` 导致 `stack > drawer > tabs` 下 DeepLink 失败的问题；对齐双端 `isStackRoot`、Drawer 内 `push`、Modal 禁止再 `present`、`dismiss`/`hideModal` 动画、`switchTab` 越界校验及容器化 `presentLayout`/`showModalLayout` 的 `currentRoute()` 字段。
- **防御性与安全性**：修复 JS `LifecycleEventHandler` 页面销毁后状态回退为 `created`/`pending`、拦截器抛错泄漏结果监听、`useVisibleEffect` 误接 `async` 回调、`StackRouteHandler` 忽略 `target.mode` 与 `DeepLink` 前缀边界校验问题；收窄 iOS dismiss swizzle 避免误伤第三方原生弹窗；修复 iOS `updateOptions({ screenBackgroundColor })` 根视图同步与多处 `nil` 容器保护。
- **Android `com.navigation.androidx` 现代化**：移除 `InternalFragment` 与 `DrawerLayout`/`ViewDragHelper` 反射，迁移至 `OnBackPressedCallback`，并在 `DrawerFragment` 动作被手势打断或销毁时保证回调收敛。

## 4.1.0

### 新增

- **iOS**：适配 `UIScene` 生命周期，`HBDReactBridgeManager` 新增 `mainWindow` 方法，优先从活跃的 `UIWindowScene` 及其 `SceneDelegate` 获取或创建主窗口，同时保持对传统 `AppDelegate.window` 的兼容；`HBDNativeNavigation` 与 `HBDViewController` 同步完善场景与窗口查找兜底逻辑。

### 修复

- **Android**：新增 `proguard-rules.pro` 并通过 `consumerProguardFiles` 导出混淆规则，避免开启 R8/ProGuard 后 `DrawerLayout`、`ViewDragHelper`、`ReactSurface` 与 `TabBarProvider` 相关反射或构造失败。
- **Android**：修复 `DrawerFragment` 计算最大宽度时 `dp` 与 `px` 单位混用的问题；重定向临时恢复期间跳过 `AwesomeFragment` 的系统栏/方向更新与 `DrawerFragment` 的手势状态同步。
- **Android**：修复 `LifecycleDelegate` 队列执行异常时状态未复位以及生命周期退出 `STARTED` 后仍继续执行剩余任务的问题。
- **Android**：`ReactFragment` 卸载 React 视图时重置首帧渲染与可见状态标记；`ReactSurfaceCleanup` 等待清理任务增加 5 秒超时保护，避免异常情况下无限阻塞。
- **iOS**：重建 `GlobalStyle` 时保留当前 `interfaceOrientation` 配置；iOS 16+ 切换方向时沿父控制器链及根控制器同步触发 `setNeedsUpdateOfSupportedInterfaceOrientations`；抽屉拖动手势增加菜单宽度大于 0 的除零保护。
- **JS**：调整 `VisibilityEventHandler` 的可见性通知顺序，确保全局监听器先于单页面回调执行，避免页面回调内读取到旧的全局可见状态。

### 文档与示例

- 更新 iOS 示例工程接入 `SceneDelegate` 与 `UIApplicationSceneManifest`，并同步更新 React / Native 集成文档与 DeepLink 配置文档。

## 4.0.8

### 修复

- **Android**：从重定向后的页面返回时，上一页能正确恢复到 `RESUMED` 状态。重定向过程中，被遮挡的页面及其子页面会跳过临时恢复触发的可见通知和方向请求，避免横竖屏来回切换。
- **Android**：重定向时，旧页面随新页面滑入而同步移动，保留视差动画。从没有独立返回栈条目的嵌入页面发起重定向时，按普通入栈处理。

## 4.0.7

### 修复

- **iOS**：页面可见通知等待首次 React 渲染、窗口挂载及有效尺寸，并完成待处理布局后再发送，减少依赖安全区的内容过早显示的问题。
- **iOS**：页面离开或 Reload 时取消尚未发送的可见通知；同一次出现仅通知一次，且仅在已发送可见通知后发送对应的不可见通知。
- **iOS**：修正 React Native 预编译头文件引用，统一使用 React 模块限定路径与 `ReactCommon/RCTHost.h`，避免头文件查找失败和重复定义问题。

### 优化

- **Android**：底部 Tab 项水平内边距由 `12dp` 调整为 `4dp`，缩小标签项间距。

### 文档

- 补充 iOS 页面可见通知时序，明确可见通知不代表转场动画或异步方向切换完成，也不保证业务子组件已消费安全区测量。

## 4.0.6

### 修复

- **Android**：调整强制横屏页面的方向处理，保留已有横屏方向配置，移除页面停止时强制恢复竖屏的逻辑，减少重复方向切换。

## 4.0.5

### 修复

- **Android**：强制横屏页面被移除时恢复竖屏，修复返回后屏幕方向未重置的问题。

## 4.0.4

### 行为变更

- **Android / iOS**：移除原生 Tab 切换拦截，点击 Tab 后直接切换，不再等待 JS 处理切换事件；`Navigation.setInterceptor` 不再拦截原生 Tab 点击。

## 4.0.3

### 行为变更

- **Android / iOS**：modal 默认背景改为透明，移除原生默认遮罩，遮罩效果由 RN 侧实现。
- **iOS**：modal 展示与关闭不再使用原生转场动画，便于 RN 侧统一控制遮罩与内容动画。

### 修复

- **Android**：TabBar 在尺寸变化及 Tab 项更新时重新计算布局，修复横竖屏切换后标签项宽度不正确的问题。

### 示例

- 同步底部弹层的遮罩渐变与内容滑动动画，并避免重复关闭弹层。

## 4.0.2

### 修复

- **iOS**：修复导航转场时系统导航栏闪现的问题。
- **iOS**：修复 Drawer 打开手势识别不稳定、与内容区域拖动手势冲突的问题，完善菜单挂载及可见性回调。
- **iOS**：修复 iOS 26 上 Drawer 内容圆角裁切异常的问题。
- **iOS**：修复嵌套容器布局下 `isStackRoot` 判断不准确的问题，并调整目标导航栈的查找逻辑。
- **Android**：修复嵌套 Stack 布局下 Drawer 手势状态不同步的问题，避免非根页面或不可见的 Drawer 响应打开手势。

### 优化

- **Android / iOS**：优化 Drawer 的拖动手势、开合动画以及内容圆角、阴影效果。
- **Android**：提供系统栏样式刷新入口 `setNeedsSystemBarsAppearanceUpdate`，便于在启动页退出后更新状态栏、导航栏与刘海区域布局。

### 文档与示例

- 刷新示例页面与菜单 UI，统一配色及公共组件；Android 示例在启动页退出后重新刷新系统栏样式。
- 新增 Android / iOS 抽屉手势与根布局导航回归脚本。

## 4.0.1

### 修复

- **Android**：串行处理 ReactSurface 的启动、停止与视图清理，减少页面快速退出或 Reload 时的生命周期竞态。
- **Android**：修复嵌套容器中强制横屏页面被移除时 React 视图未正确清理的问题。

### 文档与示例

- 示例工程升级至 React Native `0.85.2`，Node 最低版本提高至 `20.19.4`，同步更新构建工具及相关依赖。
- 完善 Android / iOS 构建配置与依赖下载，更新文档发布流程。

## 4.0.0

### 破坏性变更

- 移除原生 TopBar 能力，iOS `UINavigationBar` 改为始终隐藏；页面顶部 UI 需在 RN 侧实现。
- `Navigation` API 删除：`setTitleItem`、`setLeftBarButtonItem`、`setRightBarButtonItem`、`setLeftBarButtonItems`、`setRightBarButtonItems`、`setBarButtonClickEventListener`。
- `NavigationItem` 删除字段：`titleItem`、`leftBarButtonItem(s)`、`rightBarButtonItem(s)`、`topBarHidden`、`backButtonHidden`、`extendedLayoutIncludesTopBar`、`passThroughTouches`、`forceTransparentDialogWindow`。
- `NavigationOption` / `DefaultOptions` 不再支持 `topBar*` 系列配置；状态栏样式统一使用 `statusBarStyle`。
- `TabItem.hideTabBarWhenPush` 移除，push 场景不再通过该字段控制 TabBar 显隐。
- Android 不再读取 `swipeBackEnabledAndroid`、`scrimAlphaAndroid`、`fitsOpaqueNavigationBarAndroid` 全局样式选项。
- 移除 Android/iOS 字体图标 URI（`font://...`）支持。
- Android 内联 `AndroidNavigation` 源码并移除 Maven 依赖。

### 修复

- 修复 `stack > tabs > screen` 层级下 `isStackRoot` 判断错误（Android / iOS）。
- 修复该层级下 `tabBarItem` 更新不生效（iOS）。
- iOS Tab 容器将状态栏样式委托给当前选中页面，切换 Tab 后状态栏样式可正确更新。
- iOS `dismiss` 改为从 modal host 执行关闭，并在返回后恢复页面方向，减少横竖屏错乱。

### 优化

- iOS 横竖屏切换流程重构（iOS 16+ geometry update 前先刷新支持方向并结束编辑），降低旋转异常。
- iOS 强制横屏页面禁用交互式返回手势，减少转场冲突。
- React 页面改为占满容器，由 RN 统一处理安全区；Android 在含 TabBar 场景向 RN 注入 `tabBarInset`。
- 移除 `UIScrollView` 全局 hook（`didMoveToWindow` swizzle），减少对系统行为的侵入。

### 文档与示例

- 文档对齐 v4：样式与集成指南改为 RN TopBar 方案，并补充迁移说明。
- README/文档更新版本矩阵（3.x 对应 RN >= 0.83），示例工程更新到 RN 0.84 / Node >= 20。
- 示例项目移除原生 TopBar 示例页并调整启动流程（Android 迁移到 `core-splashscreen`）。

## 3.1.2

### iOS

#### Fixed

- 修复 iOS 26 上 `UIScrollView` 边缘模糊效果异常。
- 修复 TabBar dot badge 的绘制位置偏差。
- 修复首次替换 TabBar 图标时的颜色闪动问题。
- 加固 dismiss 结果分发的边界处理，降低异常时序下的结果丢失风险。
- 修复布局级 `present` / `modal` 的结果回传问题。
- 修复转场结束后 TabBar 隐藏状态恢复不正确的问题。
- 支持横屏页面的交互式返回转场。
- 修复 `redirectTo` 在目标控制器失效时的崩溃。
- 修复侧滑返回时 TabBar 首次闪现问题。
- 统一横竖屏方向控制，并修复旋转过程中的黑色方块问题。

## 3.1.1

### 修复

- **iOS**：全局 topBarHidden 时不使用假导航栏
- **iOS**：移除状态栏高度校正，局部隐藏或透明 topBar 时保证页面到顶

## 3.1.0

### 新功能

- **支持全局 topBarHidden**：可通过全局配置隐藏顶部导航栏

### 修复

- **iOS**：局部隐藏或透明 topBar 时，修正 SafeAreaInsets 顶部为状态栏高度
- **iOS**：仅全局 topBarHidden 时直接隐藏 UINavigationBar，局部通过 alpha 处理
- **iOS**：TabBar 场景下使用 tabBar 高度作为 React 视图底部 inset
- **iOS**：假导航栏过渡时补偿 SafeAreaInsets
- **iOS**：修复 TopBarStyle 页面在交互 pop 时边衬区失效的问题
- **Android**：强制横屏时禁用转场动画
- 修复可见性回调可能不触发的问题

### 优化

- 优化屏幕旋转相关逻辑
