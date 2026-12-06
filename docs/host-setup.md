# Android 与 iOS 宿主配置

Hybrid Navigation 使用应用已有的 React Host 加载页面。两种接入方式共用下面的宿主配置，区别在于页面注册完成后由谁创建根布局。

## Android

### 接入 React Native 构建和自动链接

已能运行新架构 RN 页面的项目，可直接安装导航宿主。首次引入 RN 的原生项目，先将 RN 工程模板中的构建配置合并到现有工程。Gradle Wrapper、Android SDK、Kotlin 和 NDK 版本应与所选 RN 版本配套。

| 位置 | 需要核对的配置 |
| --- | --- |
| `settings.gradle` | 加载 `@react-native/gradle-plugin`，应用 `com.facebook.react.settings` 并调用 `autolinkLibrariesFromCommand()`。 |
| 根 `build.gradle` | 引入 React Native Gradle 插件，应用 `com.facebook.react.rootproject`。 |
| `app/build.gradle` | 应用 `com.facebook.react`，在 `react` 中调用 `autolinkLibrariesWithApp()`，按所选引擎引入 React Android 和引擎依赖。 |
| `MainApplication` | 实现 `ReactApplication`，通过宿主的 `getReactHost()` 提供实例，并通过 `PackageList` 加载自动链接的包。 |
| `AndroidManifest.xml` | 声明入口 Activity 和联网权限；调试构建需要能连接 Metro。 |

完整配置可对照仓库的 [Android 工程](https://github.com/listenzz/hybrid-navigation/tree/master/android)。

### 安装导航宿主

在 `Application.onCreate()` 中加载 RN 后安装 `ReactManager`。

```java
@Override
public void onCreate() {
    super.onCreate();
    ReactNativeApplicationEntryPoint.loadReactNative(this);
    ReactManager.get().install(getReactHost());
}
```

入口 Activity 继承 `com.reactnative.hybridnavigation.ReactAppCompatActivity`，使用 AppCompat 的 NoActionBar 主题。原模板中为 `ReactActivity` 实现的 delegate 由新的基类接管。需要混合跳转时，在安装后[注册原生页面](./pass-and-return-value.md#注册原生页面)。

## iOS

### 安装 Pods

保留与宿主 RN 版本匹配的 Podfile。首次引入 RN 时，在应用 target 中用 `use_native_modules!` 自动链接依赖，通过 `use_react_native!` 配置 RN，并在 `post_install` 调用 `react_native_post_install`。可对照[示例 Podfile](https://github.com/listenzz/hybrid-navigation/blob/master/ios/Podfile)。

使用 Gemfile 的工程从根目录运行 `bundle check`，缺少 gem 时先运行 `bundle install`，再安装 Pods。随后在 Xcode 中打开生成的 workspace。

```sh
bundle exec pod install --project-directory=ios
```

### 初始化 React Host

在 AppDelegate 中持有 RN factory 及其 delegate。delegate 提供应用的 JS bundle URL（调试时使用 Metro，发布时使用打包的 bundle）。在 `application:didFinishLaunchingWithOptions:` 中创建 Host 后，将同一实例交给导航库。以下为当前示例的 Objective-C++ 片段。

```objc
#import <HybridNavigation/HybridNavigation.h>
#import <React-RCTAppDelegate/RCTReactNativeFactory.h>
#import <ReactAppDependencyProvider/RCTAppDependencyProvider.h>
#import <React/RCTDevMenu.h>

// ReactNativeDelegate 是应用的 RCTDefaultReactNativeFactoryDelegate 子类
ReactNativeDelegate *delegate = [[ReactNativeDelegate alloc] init];
delegate.dependencyProvider = [[RCTAppDependencyProvider alloc] init];
self.reactNativeDelegate = delegate;
self.reactNativeFactory = [[RCTReactNativeFactory alloc] initWithDelegate:delegate];
self.rootViewFactory = self.reactNativeFactory.rootViewFactory;

[self.rootViewFactory initializeReactHostWithLaunchOptions:launchOptions
                                       bundleConfiguration:[RCTBundleConfiguration defaultConfiguration]
                                      devMenuConfiguration:[RCTDevMenuConfiguration defaultConfiguration]];
[[HBDReactBridgeManager get] installWithReactHost:self.rootViewFactory.reactHost];
```

初始化方法以宿主 RN 的 `RCTRootViewFactory.h` 为准。例如 RN 0.83 的方法只接收 `launchOptions` 与 `devMenuConfiguration`。安装 Host 之后可按需[注册原生页面](./pass-and-return-value.md#注册原生页面)。完整的 factory 和 bundle 配置见[示例 AppDelegate](https://github.com/listenzz/hybrid-navigation/blob/master/ios/HybridNavigationExample/AppDelegate.mm)。

将窗口支持的方向交由导航库协调。

```objc
- (UIInterfaceOrientationMask)application:(UIApplication *)application
    supportedInterfaceOrientationsForWindow:(UIWindow *)window {
    return [[HBDOrientationCoordinator shared] supportedInterfaceOrientationsForWindow:window];
}
```

### 配置应用窗口

对于使用 UIScene 的单窗口应用，在 Info.plist 的 `UIApplicationSceneManifest` 中配置 SceneDelegate，并确保 AppDelegate 返回对应的 scene configuration。在 SceneDelegate 的 `scene:willConnectToSession:options:` 中为连接的 UIWindowScene 创建窗口，设置初始控制器，持有窗口并调用 `makeKeyAndVisible`。如果原先使用 `UIMainStoryboardFile` 自动创建主窗口，改由 SceneDelegate 统一创建。

导航库会从活跃的 UIWindowScene 查找主窗口并挂载根控制器。需要处理冷启动或热启动 URL 时，按宿主 RN 版本接入回调。[示例 Info.plist](https://github.com/listenzz/hybrid-navigation/blob/master/ios/HybridNavigationExample/Info.plist) · [示例 SceneDelegate](https://github.com/listenzz/hybrid-navigation/blob/master/ios/HybridNavigationExample/SceneDelegate.mm) · [iOS 深链配置](./deeplink.md#ios-配置)
