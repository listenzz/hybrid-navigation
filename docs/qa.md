# 常见问题

## 如何查看当前路由 / 路由图（调试用）

需要排查「当前在哪个页面」或「整棵 UI 层级」时，可使用：

- `Navigation.currentRoute(): Promise<Route | null>` — 返回当前可见页面的路由信息（`sceneId`、`moduleName`、`mode` 等），见 [容器与导航 - currentRoute](./navigation.md#currentroute)。
- `Navigation.navigationSnapshot()` 一次读取当前页、根布局版本和路由树，详见[导航快照](./navigation.md#navigationsnapshot)。

在仓库示例的 Navigation 页选择 **Debug → Navigation snapshot**，可展开各层的 `children` 并对照 `sceneId`。点击 **Browser** 会尝试在开发机浏览器打开本次快照。示例的 Metro 已集成查看器，也可在仓库根目录运行 `yarn snapshot:viewer` 启动独立查看器（默认端口 19840）。开发机不可达时，示例会尝试在设备浏览器打开快照。[运行示例应用](./example.md)

## 如何和 `React.Context` 一起使用

每个导航页面都有独立的 React 根。在一个页面中创建的 Provider 只覆盖该页的子树。跨页共享状态时，可以让每个页面的 Provider 引用同一个 store，再通过注册时的 HOC 注入。[HOC 示例](#如何实现-hoc)

## Android 转场时图片消失

旧版 Android 图片栈曾出现页面切换时 Fresco 隐藏图片的情况。遇到类似现象时，先记录 RN、图片库版本和复现步骤，再与历史问题核对。[Fresco 问题记录](https://github.com/facebook/fresco/issues/1841)

## 如何拦截 Android 物理返回键

如果要保护未保存的编辑，可以用同一个离开守卫处理系统返回、页面按钮和外部关闭命令。只在当前页面可见期间监听 Android 硬件返回事件时，可使用下面的 `BackHandler` 写法。[页面离开守卫](./navigation.md#usebeforeremove)

```ts
import { BackHandler } from 'react-native';
import { useVisibleEffect } from 'hybrid-navigation';

useVisibleEffect(() => {
  const handleBackPress = () => {
    // true 表示拦截，false 表示不拦截
    return false;
  };
  const subscription = BackHandler.addEventListener('hardwareBackPress', handleBackPress);
  return () => subscription.remove();
});
```

### Android 预测性返回（Predictive Back）

`ReactAppCompatActivity` 默认在根页面保持返回回调启用，以确保根页面的 JS `BackHandler` 与覆写的 `handleBackPressed()`（例如 `moveTaskToBack(false)`）正常工作。

如果应用不需要在根页面自定义返回行为，希望在 Android 13+ 上直接启用系统「预测性返回桌面」动画，可在 `MainActivity` 中覆写 `isPredictiveBackToHomeEnabled()` 返回 `true`：

```java
@Override
protected boolean isPredictiveBackToHomeEnabled() {
    return true;
}
```

开启后，当存在子页面栈、模态页、展开的抽屉或当前页设置了 `backInteractive: false` 时，框架仍会自动接管返回；回到根节点时则交由系统展示预测性返回动画。

## 如何实现 HOC

:exclamation: 实现 [HOC](https://zh-hans.reactjs.org/docs/higher-order-components.html) 时，注意传递 props 给被包裹的组件，以及注意复制 `navigationItem` 这个静态属性，如

```tsx
export function withRedux(WrappedComponent: ComponentType<any>) {
  return class ReduxProvider extends React.Component {
    // 注意复制 navigationItem
    static navigationItem = (WrappedComponent as any).navigationItem;

    static displayName = `withRedux(${WrappedComponent.displayName})`;

    render() {
      return (
        <Provider store={store}>
          {/* 注意传递 props 属性 */}
          <WrappedComponent {...this.props} />
        </Provider>
      );
    }
  };
}
```
