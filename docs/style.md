# 设置样式

从本版本开始，`hybrid-navigation` 不再提供原生 TopBar（导航栏）能力。页面顶部 UI 由 RN 自行实现，推荐在业务侧封装统一的 RN TopBar 组件。

## 全局样式

通过 `Navigation.setDefaultOptions(options)` 设置全局默认样式。

```ts
import Navigation from 'hybrid-navigation';

Navigation.setDefaultOptions({
  screenBackgroundColor: '#F8F8F8',
  statusBarStyle: 'dark-content',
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

`injectInitialMetrics` 默认关闭。开启后，iOS 和 Android 会在创建符合条件的全屏 React 页面时，通过 `NavigationProps.initialMetrics` 提供当前窗口的 `frame` 和 `insets`。调用方显式传入的 `initialMetrics` 优先。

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

当页面需要切换方向、位于 Tab 或抽屉菜单中，或原生端无法确认全屏尺寸时，页面可依赖 `SafeAreaProvider` 自行测量。注入值仅用于初始化，后续旋转和布局变化由 Provider 跟踪。它不会改写 `react-native-safe-area-context` 的 `initialWindowMetrics`。在 Android 上，位于 `Tabs` 容器内的页面还会额外收到 `NavigationProps.tabBarInset`（原生底部 TabBar 高度，单位 dp），便于配合 `SafeAreaInsetsContext` 累加底部安全区。

## 页面样式

页面级样式可通过两种方式设置：

1. 注册期静态配置（默认按需懒加载）：`Navigation.registerComponent(appKey, provider, { options: item })`
2. 运行时更新：`navigator.updateOptions(options)`

### 注册期静态配置与按需懒加载

`Navigation.registerComponent` 默认延迟到页面首次打开时才执行组件 `provider`。静态 `options` 在第三个参数中声明，注册阶段会直接上报给原生端，无需提前求值组件模块：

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

// 无静态页面配置时直接注册即可，同样默认按需加载
Navigation.registerComponent('About', () => require('./About').default);
```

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
  orientation?: ScreenOrientation;
}
```

### NavigationItem

```ts
interface NavigationItem extends NavigationOption {
  animatedTransition?: boolean;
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
Navigation.registerComponent('PlayerScreen', () => PlayerScreen, {
  options: {
    orientation: 'landscape',
  },
});

// 运行时切换方向
navigator.updateOptions({ orientation: 'auto' });
```

- 通过 `showModal` 打开的弹窗默认继承下层页面的已解析方向；如需强制指定方向，可在 `showModal` 的 `options` 中传入 `orientation`。
- 调用 `Navigation.setDefaultOptions` 更新全局默认样式不会覆盖当前前台页面已生效的方向状态。

## 状态栏

### statusBarStyle

- `light-content`：浅色文字/图标
- `dark-content`：深色文字/图标

```ts
navigator.updateOptions({
  statusBarStyle: 'dark-content',
});
```

### statusBarHidden

```ts
navigator.updateOptions({
  statusBarHidden: true,
});
```

## TabBar

### tabItem

```ts
Navigation.registerComponent('HomeScreen', () => HomeScreen, {
  options: {
    tabItem: {
      key: 'home',
      title: 'Home',
      icon: Image.resolveAssetSource(require('./images/home.png')),
    },
  },
});
```

### updateTabBar / setTabItem

```ts
navigator.updateTabBar({
  tabBarBackgroundColor: '#FFFFFF',
  tabBarItemSelectedColor: '#4CAF50',
});

navigator.setTabItem({
  index: 0,
  badge: { hidden: false, text: '99' },
});
```

> 说明：在 iOS 26 及以上版本，系统 TabBar 采用 Liquid Glass 外观，`tabBarBackgroundColor` 会被系统忽略。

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

`backInteractive`（连同旧版 `swipeBackEnabledAndroid`、`scrimAlphaAndroid`、`swipeBackEnabled`）已移除。页面拦截或禁止系统返回（iOS 侧滑返回与 Android 返回键）统一使用 [`useBeforeRemove`](./navigation.md#usebeforeremove)；若仅需禁止用户手动返回、同时放行代码主动 `pop` / `closeSelf`，可配置 `{ actions: ['back'] }`。iOS 横屏页面仍会自动禁用边缘侧滑返回。
