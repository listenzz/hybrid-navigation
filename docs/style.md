# 设置样式

从本版本开始，`hybrid-navigation` 不再提供原生 TopBar（导航栏）能力。页面顶部 UI 由 RN 自行实现，推荐在业务侧封装统一的 RN TopBar 组件。

## 全局样式

通过 `Navigation.setDefaultOptions(options)` 设置全局默认样式。

```ts
import Navigation, { BarStyleDarkContent } from 'hybrid-navigation';

Navigation.setDefaultOptions({
  screenBackgroundColor: '#F8F8F8',
  statusBarStyle: BarStyleDarkContent,
  navigationBarColorAndroid: '#FFFFFF',
  displayCutoutWhenLandscapeAndroid: true,
  tabBarBackgroundColor: '#FFFFFF',
  tabBarItemNormalColor: '#666666',
  tabBarItemSelectedColor: '#FF5722',
});
```

### DefaultOptions

```ts
interface DefaultOptions {
  injectInitialMetrics?: boolean;
  prewarmPush?: boolean;
  screenBackgroundColor?: string;
  statusBarStyle?: 'light-content' | 'dark-content';
  navigationBarColorAndroid?: string;
  displayCutoutWhenLandscapeAndroid?: boolean;
  orientation?: 'portrait' | 'landscape' | 'auto';

  tabBarBackgroundColor?: string;
  tabBarShadowImage?: {
    image?: { uri: string; scale?: number; height?: number; width?: number };
    color?: string;
  };
  tabBarItemSelectedColor?: string;
  tabBarItemNormalColor?: string;
  tabBarBadgeColor?: string;
}
```

### 首帧安全区

`injectInitialMetrics` 默认关闭，可与 `prewarmPush` 独立使用。开启后，iOS 和 Android 会在创建符合条件的全屏 React 页面时，通过 `NavigationProps.initialMetrics` 提供当前窗口的 `frame` 和 `insets`。调用方显式传入的 `initialMetrics` 优先。

```tsx
import Navigation, { type NavigationProps } from 'hybrid-navigation';
import { SafeAreaProvider } from 'react-native-safe-area-context';

Navigation.setDefaultOptions({ injectInitialMetrics: true });

function Detail({ initialMetrics }: NavigationProps<'Detail'>) {
  return (
    <SafeAreaProvider initialMetrics={initialMetrics}>
      <DetailContent />
    </SafeAreaProvider>
  );
}
```

当页面需要切换方向、位于 Tab 或抽屉菜单中，或原生端无法确认全屏尺寸时，页面可依赖 `SafeAreaProvider` 自行测量。注入值仅用于初始化，后续旋转和布局变化由 Provider 跟踪。它不会改写 `react-native-safe-area-context` 的 `initialWindowMetrics`。

### Push 入场预热

`prewarmPush` 全局默认为 `false`。可通过 `Navigation.setDefaultOptions({ prewarmPush: true })` 全局开启，也可以在页面级 `NavigationItem`（`withNavigationItem`、`registerComponent` 的 `options` 或 `push` 时传入的 `options`）中单独设置 `prewarmPush: true` / `false` 按需覆盖；未设置时继承全局值。

开启后，主窗口中符合条件的同向全屏动画 `push` 会先离屏挂载目标 React 页，收到首帧完成信号后再开始入场动画。等待上限为 iOS 180 ms、Android 280 ms。超时继续入场，跨方向或容器尺寸不匹配时直接走常规入场流程。该选项在页面入栈前生效，不支持通过 `updateOptions` 动态修改。

## 页面样式

页面级样式可通过三种方式设置：

1. 组件静态配置：`withNavigationItem(item)`
2. 注册期静态配置（支持懒加载）：`Navigation.registerComponent(appKey, provider, { options: item })`
3. 运行时更新：`Navigation.updateOptions(sceneId, options)`

### 按需懒加载注册

当页面模块较多时，可以在 `Navigation.registerComponent` 的第三个参数中传入静态 `options` 或 `lazy: true`，这样注册阶段不会立即执行组件 provider，直到页面首次打开时才加载对应模块：

```ts
Navigation.registerComponent(
  'Detail',
  () => require('./Detail').default,
  {
    path: '/detail/:id',
    options: {
      statusBarStyle: 'light-content',
    },
  },
);

// 无静态页面配置时可直接声明 lazy: true
Navigation.registerComponent(
  'About',
  () => require('./About').default,
  { lazy: true },
);
```

> 启用懒加载（传入 `options` 或 `lazy: true`）时，组件上的 `withNavigationItem` 静态配置会被忽略；两者均未传时保持原有 `withNavigationItem` 兼容行为（注册期会执行 provider 读取静态配置）。

### NavigationOption

```ts
type ScreenOrientation = 'portrait' | 'landscape' | 'auto';

interface NavigationOption {
  screenBackgroundColor?: string;
  statusBarHidden?: boolean;
  statusBarStyle?: 'light-content' | 'dark-content';
  navigationBarColorAndroid?: string;
  navigationBarHiddenAndroid?: boolean;
  displayCutoutWhenLandscapeAndroid?: boolean;
  homeIndicatorAutoHiddenIOS?: boolean;
  backInteractive?: boolean;
  orientation?: ScreenOrientation;
}
```

### NavigationItem

```ts
interface NavigationItem extends NavigationOption {
  animatedTransition?: boolean;
  prewarmPush?: boolean;
  tabItem?: {
    key?: string;
    title: string;
    icon?: { uri: string; scale?: number; height?: number; width?: number };
    unselectedIcon?: { uri: string; scale?: number; height?: number; width?: number };
  };
}
```

## 屏幕方向（三态方向）

v5.0 移除了 `forceScreenLandscape`，改为统一的三态 `orientation` 配置：

- `'portrait'`：锁定竖屏（默认）
- `'landscape'`：锁定横屏
- `'auto'`：跟随系统自由旋转（iOS 手机为除倒置外全方向，iPad 为全方向；Android 为 `SCREEN_ORIENTATION_FULL_USER`）

支持页面静态声明与运行时动态切换：

```ts
// 静态进入横屏
export default withNavigationItem({
  orientation: 'landscape',
})(PlayerScreen);

// 运行时切换方向
Navigation.updateOptions(sceneId, { orientation: 'auto' });
```

- 通过 `showModal` 打开的弹窗默认继承下层页面的已解析方向；如需强制指定方向，可在 `showModal` 的 `options` 中传入 `orientation`。
- 调用 `Navigation.setDefaultOptions` 更新全局默认样式不会覆盖当前前台页面已生效的方向状态。

## 状态栏

### statusBarStyle

- `light-content`：浅色文字/图标
- `dark-content`：深色文字/图标

```ts
Navigation.updateOptions(sceneId, {
  statusBarStyle: 'dark-content',
});
```

### statusBarHidden

```ts
Navigation.updateOptions(sceneId, {
  statusBarHidden: true,
});
```

## TabBar

### tabItem

```ts
withNavigationItem({
  tabItem: {
    key: 'home',
    title: 'Home',
    icon: Image.resolveAssetSource(require('./images/home.png')),
  },
})(HomeScreen);
```

### updateTabBar / setTabItem

```ts
Navigation.updateTabBar(sceneId, {
  tabBarBackgroundColor: '#FFFFFF',
  tabBarItemSelectedColor: '#4CAF50',
});

Navigation.setTabItem(sceneId, {
  index: 0,
  badge: { hidden: false, text: '99' },
});
```

## 迁移说明（TopBar 移除）

以下字段与 API 已删除：

- 字段：`topBar*`、`titleItem`、`leftBarButtonItem(s)`、`rightBarButtonItem(s)`、`backButtonHidden`、`extendedLayoutIncludesTopBar`
- API：`Navigation.setTitleItem`、`setLeftBarButtonItem(s)`、`setRightBarButtonItem(s)`

推荐迁移方式：

1. 页面内引入统一 RN TopBar 组件。
2. 标题、左右按钮、背景色、透明度、阴影改为 RN 组件本地状态控制。
3. 状态栏样式改用 `statusBarStyle`。

## 迁移说明（passThroughTouches 移除）

`passThroughTouches` 已从 `NavigationItem` 中移除，且不再提供兼容占位行为（no-op）。

## 迁移说明（返回交互）

页面返回交互统一通过 `backInteractive` 控制；`swipeBackEnabledAndroid`、`scrimAlphaAndroid`、`swipeBackEnabled` 不再作为公开配置项提供。
