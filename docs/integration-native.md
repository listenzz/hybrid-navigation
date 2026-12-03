# 为原生项目添加 RN 模块

适用于已有 iOS 或 Android 导航入口、希望逐步引入 RN 页面的项目。JavaScript 负责注册页面，原生宿主决定何时展示第一个页面，并持有根布局。

## 创建 RN 项目

已有 RN 运行环境时，直接在现有工程安装 `hybrid-navigation`。首次引入 RN 时，可在独立目录创建 RN 工程模板，将 JS 入口、依赖清单和所需的构建配置合入现有项目，保留原生业务工程。

```sh
npx @react-native-community/cli init MyApp
```

下面假设 `package.json`、`android/` 和 `ios/` 同级。若使用其它目录结构，在 `react-native.config.js` 的 `project` 中配置 Android 和 iOS 工程路径。随后在包含 `package.json` 的目录运行 `yarn add hybrid-navigation`。

## RN 项目配置

在 JS 入口注册原生宿主可以打开的页面。以下示例以 `Home` 为第一个 RN 页面，根布局由下文的 Activity 或控制器创建。

```js
import Navigation from 'hybrid-navigation';
import Home from './Home';

Navigation.startRegisterComponent();
Navigation.registerComponent('Home', () => Home);
Navigation.endRegisterComponent();
```

## Android 项目配置

完成[Android 宿主配置](./host-setup.md#android)后，在 Manifest 中声明一个继承自 `ReactAppCompatActivity` 的入口 Activity。单页入口只需返回已注册的模块名；基类会把它放入 Stack。原生业务页面可以通过 Intent 启动这个 Activity。

```java
import com.reactnative.hybridnavigation.ReactAppCompatActivity;

public class ReactEntryActivity extends ReactAppCompatActivity {
    @Override
    protected String getMainComponentName() {
        return "Home";
    }
}
```

需要自定义根布局时，改为覆写 `onCreateMainComponent()`。使用 `getReactManager().createFragment(moduleName, props, options)` 创建各个页面，组装成 Stack 或 Tab 后调用 `setActivityRootFragment(root)`。

例如，业务需要一个 RN 首页和一个原生设置页时，先按名注册原生页 `Settings`，再在入口 Activity 中组合两个页面。

```java
@Override
protected void onCreateMainComponent() {
    ReactStackFragment home = new ReactStackFragment();
    home.setRootFragment(getReactManager().createFragment("Home"));
    home.setTabBarItem(new TabBarItem("首页"));

    ReactStackFragment settings = new ReactStackFragment();
    settings.setRootFragment(getReactManager().createFragment("Settings"));
    settings.setTabBarItem(new TabBarItem("设置"));

    ReactTabBarFragment tabs = new ReactTabBarFragment();
    tabs.setChildFragments(home, settings);
    setActivityRootFragment(tabs);
}
```

## iOS 项目配置

完成[iOS 宿主配置](./host-setup.md#ios)后，让宿主实现 `HBDReactBridgeManagerDelegate`，并在安装 React Host 时设置 `[HBDReactBridgeManager get].delegate = self`。注册完成的回调是按模块名创建 RN 页面的时机。

```objc
- (void)reactModuleRegisterDidCompleted:(HBDReactBridgeManager *)manager {
    HBDViewController *home = [manager viewControllerWithModuleName:@"Home"
                                                             props:nil
                                                           options:nil];
    HBDNavigationController *stack =
        [[HBDNavigationController alloc] initWithRootViewController:home];
    [manager setRootViewController:stack];
}
```

此例将 RN 页面设为根页面。若要保留原生首页，可在注册完成后，等用户点击业务入口时再创建 `home`，由已有导航控制器推入。需要让 RN 反向打开原生页面时，继续阅读[原生页面注册、跳转与传值](./pass-and-return-value.md)。
