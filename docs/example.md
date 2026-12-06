# 运行示例应用

仓库根目录是示例应用，使用工作区中的 `packages/navigation`。从这里可以观察同一套导航操作在 iOS 和 Android 上的表现。

## 开发环境

示例使用 React Native 0.88.1、React 19.3.0 和 Yarn Classic。Node.js 可使用 22.x（≥ 22.13）或 24.x（≥ 24.3），也可使用 26 及以上版本。这些版本同时满足仓库和当前 React Native 依赖的要求。

```sh
git clone https://github.com/listenzz/hybrid-navigation.git
cd hybrid-navigation
yarn install --frozen-lockfile
yarn start
```

保持 Metro 运行（默认监听 `localhost:8085`），在另一个终端从仓库根目录执行对应平台的命令。

## Android

准备 Android 设备或模拟器，在 Android Studio 中打开 `android/`，Gradle JDK 使用 17。安装项目声明的 SDK 后，可通过 Android Studio 运行，也可在首次安装时执行以下命令。

```sh
yarn android
```

示例 Android 端默认连接 `localhost:8085`。通过 Android Studio 或 USB 调试时，如果设备或模拟器连不上本机 Metro，可执行 `adb reverse tcp:8085 tcp:8085`，再重新加载应用。

## iOS

在安装了 Xcode 的 Mac 上，用项目锁定的 CocoaPods 安装依赖。先执行 `bundle check`，若提示缺少 gem，执行 `bundle install`。

```sh
bundle exec pod install --project-directory=ios
yarn ios
```

也可以在 Xcode 中打开 `ios/HybridNavigationExample.xcworkspace` 运行。双端修改 JS 或 TS 后优先观察 Fast Refresh，必要时关闭并重新打开应用。修改原生代码后重新构建并安装。

## 可以观察什么

| 操作 | 可观察的结果 |
| --- | --- |
| 在 Navigation 页选择 **Present result**，输入文字并确认 | 返回发起页面后显示结果。可对照[页面返回值](./pass-and-return-value.md)。 |
| 在 Options 页选择 **Leave guard**，点击 **Close self** | **Stay** 保留当前页，**Leave anyway** 继续原关闭动作。可对照[离开守卫](./navigation.md#usebeforeremove)。 |
| 在 Navigation 页的 Debug 区点击 **Navigation snapshot** | 可展开当前页与各层容器。点击 **Browser** 查看本次采集的快照，详见[快照调试](./qa.md)。 |

已有的 [Android 演示 APK](https://todoit.oss-cn-shanghai.aliyuncs.com/app-release.apk) 可单独下载。要验证当前工作树的行为，请从源码运行示例。
