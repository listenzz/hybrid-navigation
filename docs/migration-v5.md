# v4 -> v5 迁移指南

`hybrid-navigation` v5.0 面向 React Native `>= 0.83` 新架构（React `>= 19.2`、Android `compileSdk/targetSdk 36` / `minSdk 24`、iOS `15.1+`），完成了 TurboModule 强类型 Promise 化、Scene Lifecycle FSM、独立三态方向协调器、单 Host 串行命令队列与 Android `com.navigation.androidx` 零反射现代化。

从 v4 升级时，先按速查表修改调用点。已有 5.x 项目升级时，请核对[从较早的 v5 版本升级](#从较早的-v5-版本升级)。

## Breaking Changes 速查表

| 变更项 | v4.x 旧写法 | v5.0 新写法 |
| --- | --- | --- |
| 页面返回结果 | `const [code, data] = await navigator.present('Picker')` | `const res = await navigator.present('Picker')`（判别联合 `ok` / `cancel` / `blocked`） |
| 命令执行结果 | `Promise<boolean>` | `Promise<DispatchResult>`（`{ ok, code, message? }`） |
| 根布局设置 | `Navigation.setRoot(layout, true)` | `Navigation.setRoot(layout, { stickyAndroid: true })` |
| 拦截器与根布局监听 | `Navigation.setInterceptor(...)` / `Navigation.setRootLayoutUpdateListener(...)` | `Navigation.addInterceptor(...)` / `Navigation.addRootLayoutUpdateListener(...)`（多订阅，返回 `NavigationSubscription`） |
| 路由跳转返回值 | `router.open(path): Promise<void>` | `router.open(path): Promise<DispatchResult>`（并发调用按 latest-wins 自动 supersede 旧跳转） |
| 横竖屏配置 | `forceScreenLandscape: true` | `orientation: 'portrait' \| 'landscape' \| 'auto'`（支持 `updateOptions` 运行时切换） |
| iOS 宿主旋转入口 | `return [GlobalStyle globalStyle].interfaceOrientation;` | `return [[HBDOrientationCoordinator shared] supportedInterfaceOrientationsForWindow:window];` |
| iOS 公开符号前缀 | `GlobalStyle`、`ResultOK/Cancel/Block`、`vc.sceneId`、`setResultCode:resultData:`、`didReceiveResultCode:...` | `HBDGlobalStyle`、`HBDResultOK/Cancel`、`vc.hbd_sceneId`、`hbd_setResultCode:resultData:`、`hbd_didReceiveResultCode:...` |
| 生命周期事件 | `onComponentAppear` / `onComponentDisappear` | `onSceneStateChange`、`useSceneState()`、`useSceneVisible()`、`navigator.addLifecycleListener` / `Navigation.addGlobalLifecycleListener`（`useVisibleEffect` 保留） |
| 抽屉交互控制 | `NativeGarden.setMenuInteractive`（无返回值） | `navigator.setMenuInteractive(enabled)`（经 `DrawerNavigator` 分发，返回 `Promise<DispatchResult>`） |
| 已移除废弃项 | `NativeGarden` 独立模块、`NativeGarden.getConstants().TOOLBAR_HEIGHT`、`navigator.state.params / setParams`、自定义 React TabBar（`tabBarModuleName`）、`onSwitchTab` 事件、iOS `hbd_swipeBackEnabled`、Android `InternalFragment` | 已彻底移除（`NativeGarden` 样式能力合并入 `NativeNavigation`） |

## 1. 页面返回结果改为结构化 `NavigationResult<T>`

`push`、`present`、`showModal` 统一返回判别联合对象：

```ts
export type CancelReason = 'dismissed' | 'unmounted' | 'root_reset';
export type NavigationResult<T = unknown> =
  | { status: 'ok'; code: number; data: T | null }
  | { status: 'cancel'; code: 0; reason: CancelReason }
  | { status: 'blocked'; reason: DispatchResultCode };
```

迁移示例：

```diff
- const [resultCode, data] = await navigator.present<{ text?: string }>('Result');
- if (resultCode === RESULT_OK) {
-   setText(data?.text);
- } else if (resultCode === RESULT_BLOCK) {
-   ...
- } else {
-   ...
- }
+ const result = await navigator.present('Result');
+ if (result.status === 'ok') {
+   setText(result.data?.text);
+ } else if (result.status === 'blocked') {
+   console.warn('blocked:', result.reason);
+ } else {
+   console.info('canceled:', result.reason);
+ }
```

`RESULT_OK`（`-1`）、`RESULT_CANCEL`（`0`）以及 `navigator.setResult(resultCode, data)` 保持兼容；自定义正数 `resultCode >= 1` 会归入 `status: 'ok'` 并保留 `result.code`。`RESULT_BLOCK` 已移除，命令被拦截或拒执统一通过 `result.status === 'blocked'` 与 `result.reason` 判断。

## 2. 命令返回 `Promise<DispatchResult>` 与多订阅制

`Navigation.setRoot`、`Navigation.dispatch`、`router.open` 以及 `navigator.pop` / `popTo` / `popToRoot` / `redirectTo` / `dismiss` / `closeSelf` / `switchTab` / `toggleMenu` / `openMenu` / `closeMenu` / `setMenuInteractive` 统一返回 `Promise<DispatchResult>`：

```ts
const res = await navigator.pop();
if (!res.ok) {
  console.warn(res.code, res.message);
}
```

按 `res.ok` 判断命令是否成功，再按 `res.code` 处理失败原因。完整返回码见[命令分发](./navigation.md#dispatch)。

`setRoot` 第二个参数收敛为选项对象，拦截器与根布局监听均升级为可叠加订阅：

```ts
const sub1 = Navigation.addRootLayoutUpdateListener(
  () => DeepLink.deactivate(),
  () => DeepLink.activate('hbd://'),
);
const sub2 = Navigation.addInterceptor((action, params) => false);

await Navigation.setRoot(layout, { stickyAndroid: true });
```

## 3. 可选开启强类型泛型路由（`NavigationParamList`）

在任意 `.d.ts`（注意避免与同目录 `.tsx` 重名，如 `src/routes.d.ts`）中扩充 `NavigationParamList`：

```ts
import type { ScreenRoute } from 'hybrid-navigation';

declare module 'hybrid-navigation' {
  interface NavigationParamList {
    Home: ScreenRoute;
    Detail: ScreenRoute<{ id: string }, { saved: boolean }>;
  }
}
```

扩充后，`Navigation.registerComponent`、`Screen`、`NavigationProps<'Detail'>`、`useNavigator<'Detail'>()`、`navigator.push('Detail', { id: '1' })` 及返回结果类型都会自动推导；未扩充时自动回退为宽松模式。

## 4. 三态方向与 iOS 旋转入口迁移

1. 将页面静态配置中的 `forceScreenLandscape: true` 替换为 `orientation: 'landscape'`，可选值 `'portrait' | 'landscape' | 'auto'`，全局默认可在 `Navigation.setDefaultOptions({ orientation: 'portrait' })` 配置。
2. 支持页面内通过 `navigator.updateOptions({ orientation })` 动态切换方向；`showModal` 默认继承下层页面方向，也可在 `options` 中显式指定 `orientation` 覆盖。
3. **iOS `AppDelegate.mm` 必须更新**：

```diff
 - (UIInterfaceOrientationMask)application:(UIApplication *)application supportedInterfaceOrientationsForWindow:(UIWindow *)window {
-    return [GlobalStyle globalStyle].interfaceOrientation;
+    return [[HBDOrientationCoordinator shared] supportedInterfaceOrientationsForWindow:window];
 }
```

## 5. Scene Lifecycle FSM

底层以单一状态机（内部维护挂载与首帧门控，对外广播 `'created' | 'visible' | 'invisible' | 'destroyed'`）替代分散的布尔标记与可见性事件：

- 组件可见期间的副作用继续使用 `useVisibleEffect`。旧可见性属性和监听器的替代方式见[可见性 API 迁移](./lifecycle.md#从旧可见性-api-迁移)。
- 新增 `useSceneState()`、`useSceneVisible()`、`navigator.lifecycleState`、`navigator.addLifecycleListener(listener)` 与 `Navigation.addGlobalLifecycleListener(listener)`。
- 场景资源清理以原生 `'destroyed'` 事件为单一事实来源，兼容 React 19 `<StrictMode>` 与 Fast Refresh。

## 6. 单 Host 串行调度与 iOS 符号治理

- 双端聚焦单主窗口 / 单主 Activity（单 Host）模型，统一在 Host 层提供串行命令队列与宿主销毁时的 Promise 全量结算。
- iOS 公开类、全局常量与 Category 方法统一补齐 `HBD` 前缀（`HBDGlobalStyle`、`HBDResultOK/Cancel`、`vc.hbd_sceneId`、`hbd_setResultCode:resultData:`、`hbd_didReceiveResultCode:resultData:requestCode:`、`hbd_redirectToViewController:...`），并在 CocoaPods 中隐藏内部头文件；全局 `UIViewController` swizzle 收窄至受管控制器范围，不再影响第三方原生 SDK 弹窗回调。

## 7. Android `com.navigation.androidx` 现代化

- `AwesomeFragment` 直接继承 `androidx.fragment.app.Fragment`，移除了 `androidx.fragment.app.InternalFragment`。
- `HybridDrawerLayout` 改为无反射自研 `ViewGroup`（移除对 `DrawerLayout`/`ViewDragHelper` 的反射与混淆规则）。
- `AwesomeActivity` 改为标准 `OnBackPressedCallback`，不再覆写废弃的 `onBackPressed()`；保留 `handleBackPressed()` 与 `isPredictiveBackToHomeEnabled()` 扩展点。
- 远程 Tab 图标加载改为后台异步线程 + 内存缓存，不再在主线程开启 `StrictMode.permitNetwork()`。

## 从较早的 v5 版本升级

从较早的 5.x 版本升级时，按以下清单检查调用点与行为变化：

| 原入口 / 行为 | 替换方式与说明 |
| --- | --- |
| `navigator.visibility`、页面和全局可见性监听器 | 按[可见性迁移表](./lifecycle.md#从旧可见性-api-迁移)替换。可见期间的副作用可继续使用 `useVisibleEffect`，仅关心是否可见且希望隔离其他生命周期状态重渲染时可使用 `useSceneVisible()`。 |
| `Visibility`、`VisibilityEventListener`、`GlobalVisibilityEventListener` | 对应使用 `SceneLifecycleState`、`SceneLifecycleListener`、`GlobalSceneLifecycleListener`。回调按完整生命周期状态处理。 |
| `BuildInLayout` | 内置容器和页面使用 `BuiltInLayout`，还要接受自定义布局时使用 `Layout`。 |
| `ResultType` | 原别名等价于 `unknown`。可直接标注具体业务数据类型，异步页面返回值使用 `NavigationResult<T>`。 |
| `Navigation.routeGraph()` | 已移除，改用 `(await Navigation.navigationSnapshot()).layers`。 |
| `NavigationSnapshot.topologyVersion` | 已移除，根布局代际校验统一使用 `rootGeneration`。 |
| `navigator.hideModal()` / `'hideModal'` | 已移除，关闭当前页改用 `navigator.closeSelf()`，关闭下层或当前层弹窗改用 `navigator.dismiss()`；`useSceneExitHandler` 仅由 `closeSelf()` 触发。 |
| `navigator.pushLayout` / `presentLayout` / `showModalLayout` | 已移除，统一使用 `push` / `present` / `showModal` 或 `Navigation.setRoot`。 |
| `DefaultOptions.prewarmPush` / `NavigationItem.prewarmPush` | 已移除，删除对应配置项即可。 |
| `Navigation.result(sceneId, requestCode)` | 已移除；等待页面返回结果统一使用 `await navigator.push(...)` / `present(...)` / `showModal(...)`。 |
| `Navigation` 上的页面级方法（`setResult`、`isStackRoot`、`currentTab`、`isSceneCovered`、`getSceneState`、`addLifecycleListener`、`addBeforeRemoveListener`、`findSceneIdByModuleName`、`updateOptions`、`updateTabBar`、`setTabItem`、`setMenuInteractive`） | 统一收敛到 `Navigator` 实例（如 `navigator.updateOptions(...)`、`navigator.isCovered()`、`navigator.currentTab()`、`navigator.lifecycleState`、`navigator.addLifecycleListener(...)`、`navigator.addBeforeRemoveListener(...)`、`Navigator.find(moduleName)`，页面外使用 `Navigator.of(sceneId)`）；`Navigation` 仅保留应用级全局入口与底层 `dispatch`。 |
| `Navigation.dispatch(sceneId, 'switchTab', { tabKey })` | 移除冗余参数 `tabKey`，统一直接传 `{ to: number \| string }`。 |
| Android `AwesomeFragment.setDefinesPresentationContext` / `definesPresentationContext` | 移除无使用方的嵌套呈现上下文逻辑，双端统一使用顶层 Activity / Window 呈现语义。 |
| `router.open()` 并发行为 | 由串行排队改为 latest-wins：新发起且匹配有效路由、未被拦截的跳转会自动 supersede 尚未完成的旧跳转（返回 `code: 'superseded'`）；无效路径不再打断进行中的跳转。 |
| 双端 `showModal` 生命周期、状态栏与抽屉异步行为 | 双端对齐：受管 `showModal` 覆盖期间下层页面进入 `invisible`，关闭后恢复 `visible`；在弹窗 `options` 中显式设置的 `statusBarStyle` / `statusBarHidden` / `navigationBarHiddenAndroid` 现已在双端生效；iOS 抽屉 `openMenu` / `closeMenu` / `toggleMenu` 改为等待动画结束后结算 Promise，并移除非刘海屏隐藏状态栏特判。 |
| `withNavigationItem` / `RouteConfig.lazy` | 已移除；静态页面配置统一通过 `Navigation.registerComponent(appKey, provider, { options })` 传入，组件注册默认按需懒加载。 |
| `BarStyleLightContent` / `BarStyleDarkContent` | 已移除；直接使用字面量 `'light-content'` 与 `'dark-content'`。 |
| `RESULT_BLOCK` / `HBDResultBlock` / `NavigationResult` 中 `blocked.code` | 已移除；命令被拦截或拒执统一通过 `result.status === 'blocked'` 与 `result.reason` 判断，`cancel.code` 收窄为字面量 `0`。 |
| `Route.requestCode` | 已移除内部请求码字段。 |
| 入口包导出收敛（`export *` 移除） | `hybrid-navigation` 主入口改为显式白名单导出，不再暴露内部 `*RouteHandler`、`NavigationContext`、`isTargetLocateIn` 等实现细节。 |
| `navigator.switchTab` 拦截器 `params.from` | 不再为读取当前索引额外发起 `currentTab()` 原生往返，`params.from` 统一为发起页 `moduleName`（如需当前 Tab 索引请在拦截器内调用 `Navigator.of(params.sceneId).currentTab()`）。 |
| `push` / `pop` 遮挡与栈底校验、`useSceneExitHandler` 返回键联动 | `push` / `pop` 对齐统一遮挡检查（被覆盖返回 `covered`），栈根调用 `pop()` 返回 `invalid_action`；挂载 `useSceneExitHandler` 的页面自动接管 Android 物理返回键播放退场动画。 |
| `backInteractive`（及原生 `hbd_backInteractive` / `isBackInteractive()`） | 已移除；拦截或禁止系统返回统一改用 [`useBeforeRemove`](./navigation.md#usebeforeremove)（仅禁止用户返回、放行代码导航时传 `{ actions: ['back'] }`），Android 根页面退出拦截交由宿主 `handleBackPressed()` 或 `BackHandler` 处理。 |
