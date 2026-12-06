# 集成到以 RN 为主的项目

适用于由 JavaScript 决定首页和导航栈的应用。完成接入后，应用启动会显示注册为 `App` 的页面，并为它提供可执行 `push` 的导航栈。

## 添加依赖

在 RN 项目根目录用项目的包管理器安装导航库，例如运行 `yarn add hybrid-navigation` 或 `npm install hybrid-navigation`。接入前可核对[版本兼容范围](./README.md#版本兼容)。

## RN 项目配置

在入口文件（通常是 `index.js`）中，将模板的 `AppRegistry.registerComponent` 调用替换为以下注册流程。每个可独立打开的页面都要有唯一的模块名，布局通过这个名字引用页面。

```js
import Navigation from 'hybrid-navigation';
import App from './App';

Navigation.startRegisterComponent();
Navigation.registerComponent('App', () => App);
Navigation.endRegisterComponent();

Navigation.setRoot({
  stack: {
    children: [{ screen: { moduleName: 'App' } }],
  },
});
```

需要统一配置状态栏时，在注册前调用 `Navigation.setDefaultOptions`，并移除页面中重复控制状态栏的 `<StatusBar />`。页面顶部的标题和按钮由 RN 组件渲染。[设置样式](./style.md) · [根布局与容器组合](./navigation.md#setroot)

### 支持 Redux

每个注册页面都有独立的 React 根。需要共享 Redux store 时，在注册前把包装函数传给 `Navigation.startRegisterComponent(withRedux)`，使每个页面的 Provider 都使用同一个 store。包装函数需要透传页面 props 和静态样式。[完整 HOC 示例](./qa.md#如何实现-hoc)

## Android 项目配置

按[Android 宿主配置](./host-setup.md#android)安装 `ReactManager`。由 JS 设置根布局时，入口 Activity 使用 `ReactAppCompatActivity` 的默认实现，由它处理 `setRoot` 提交的布局。

```java
import com.reactnative.hybridnavigation.ReactAppCompatActivity;

public class MainActivity extends ReactAppCompatActivity {}
```

## iOS 项目配置

按[iOS 宿主配置](./host-setup.md#ios)安装 Pods、初始化 React Host 并配置应用窗口。JS 注册完成后，`Navigation.setRoot` 会把包含 `App` 的导航栈装入这个窗口。

## 关于闪屏

示例在 Android 的入口 Activity 中安装启动屏，并在根 Fragment 设置后将其隐藏；iOS 的 SceneDelegate 先显示 LaunchScreen，再由导航库挂载根控制器。[Android 示例](https://github.com/listenzz/hybrid-navigation/blob/master/android/app/src/main/java/com/reactnative/hybridnavigation/example/MainActivity.java) · [iOS 示例](https://github.com/listenzz/hybrid-navigation/blob/master/ios/HybridNavigationExample/SceneDelegate.mm)
