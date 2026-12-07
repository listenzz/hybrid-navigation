# Hybrid Navigation Agent Guide

## 示例应用 Metro 端口约定

- 根目录示例应用（iOS 与 Android）统一使用 `localhost:8085` 连接 Metro，避免与本机其他 React Native 仓库默认的 `8081` 端口冲突。
- **Metro / 脚本**：`metro.config.js` 固定 `server.port = 8085`；`yarn start`、`yarn ios`、`yarn android` 均默认携带 `--port 8085`。排查或启动 Metro 前，先检查 `http://127.0.0.1:8085/status`，不要占用或关闭其他仓库在 `8081` 上运行的 Metro。
- **双端默认配置**：iOS（`ios/HybridNavigationExample/AppDelegate.mm`）与 Android（`android/gradle.properties`、`android/app/src/main/java/com/reactnative/hybridnavigation/example/MainApplication.java`）均在 `DEBUG` 模式下默认指向 `localhost:8085`；仅在未通过 Dev Menu 手动配置 Bundler 地址时写入默认值，不会覆盖手动设置。
- **Android 端口转发**：通过 `adb` 或 Android Studio 直接启动模拟器或真机时，需确保已对当前设备的 `<serial>` 建立 `adb -s <serial> reverse tcp:8085 tcp:8085`（`yarn android --device <serial>` 会自动执行）。

## 专属调试模拟器约定

为避免与本机其他并行项目（如 `ldmower` 复用的 `iPhone 17 Pro` / AVD `ANTHBOT_Pixel_3a_API_36`、`MyUiDemo` 使用的 `MyUiDemo iPhone 17 Pro` / AVD `MyUiDemo_Pixel_3a_API_36`）发生设备抢占，本仓库示例应用固定使用以下专属模拟器：

- **iOS 专属模拟器**：`HybridNavigation iPhone 17 Pro`（UDID：`02AF91C0-22AC-45B5-B20B-4B59BE0D8B69`，iOS 27.2）。
  - 启动与调试：`xcrun simctl boot 02AF91C0-22AC-45B5-B20B-4B59BE0D8B69`、`yarn ios --udid 02AF91C0-22AC-45B5-B20B-4B59BE0D8B69`（Metro 已运行时可加 `--no-packager`）；按 UDID 可在后台直接通过 `xcrun simctl` 与 `axe` 调试，不要求单独拉起独立窗口。
  - 构建、安装、UI 检查与交互统一显式传 `--udid 02AF91C0-22AC-45B5-B20B-4B59BE0D8B69`（如 `axe describe-ui --agent --udid 02AF91C0-22AC-45B5-B20B-4B59BE0D8B69`、`xcrun simctl ... 02AF91C0-22AC-45B5-B20B-4B59BE0D8B69`），不要操作其他项目的模拟器。
- **Android 专属模拟器**：AVD `HybridNavigation_Pixel_3a_API_36`（默认通过 `android emulator start --headless` 后台启动，使 **Android Device Hub** 面板正常识别为 `Online` 并提供 Mirror）。
  - 启动命令：`~/.local/bin/android emulator start --headless HybridNavigation_Pixel_3a_API_36`
  - 端口转发、构建安装与交互统一先通过 `android emulator list --long`（或 `adb -s <serial> shell getprop ro.boot.qemu.avd_name`）解析 `HybridNavigation_Pixel_3a_API_36` 的实际 `<serial>`，再显式指定 `-s <serial>` / `--device <serial>`（如 `adb -s <serial> reverse tcp:8085 tcp:8085`、`yarn android --device <serial>`、`adb -s <serial> install -r android/app/build/outputs/apk/debug/app-debug.apk`、`android layout --device <serial>`），不要操作归属其他项目 AVD 的模拟器。

## 移动端构建与重载策略

在执行 iOS / Android 调试或自动化任务时：

- 默认只在上述专属模拟器中运行示例应用；如果目标专属模拟器已就绪且示例应用可直接打开，不要默认执行 `yarn ios` / `yarn android`。
- 修改 JS / TS 代码后，优先依赖 Fast Refresh。
- 如果 Fast Refresh 失效，先关闭并重新打开应用，不要直接重编。
- 仅在应用无法打开/尚未安装、没有可用目标设备，或修改了需要重新编译安装的原生代码时，再执行 `yarn ios` / `yarn android`。
- 安装或更新 iOS Pods 时使用项目 Bundler 锁定的 CocoaPods（先 `bundle check`，缺失再 `bundle install`），执行 `bundle exec pod install --project-directory=ios`，不要直接调用全局 `pod`。

## 库代码校验

- 根目录是示例应用，发布的 npm 包位于 `packages/navigation/`。示例在开发期直接消费 `packages/navigation/src/`，修改库源码后除运行根 `yarn tsc` / `yarn lint` 外，还应运行 `yarn --cwd packages/navigation build` 检查产物与类型声明。
- 修改 `packages/navigation/src/NativeNavigation.ts`（TurboModule Spec）后，需重新执行原生构建以触发 Codegen（iOS 需重新执行 `bundle exec pod install --project-directory=ios`）。

## 单元测试

- 不要添加单元测试

## 文档维护

- 根 README 和 npm 包 README 提供接入入口。版本兼容范围维护在 `docs/README.md`，发布包的依赖下限以 `packages/navigation/package.json` 为准。仓库示例的版本和运行命令维护在 `docs/example.md`。
- 两条接入指南分别说明 JS 和原生如何设置根布局，公共原生接线维护在 `docs/host-setup.md`。公开 API 变更时，同步更新对应主题页。跨版本替换写入迁移指南，发布记录写入 `CHANGELOG.md`。
- 新增或移动主题页时，同步更新文档首页和 `docs/.vuepress/config.js` 的侧栏，检查原有页面与章节链接。站内使用相对 Markdown 链接，npm README 使用可在包页面打开的完整链接。文档站可用 `yarn docs:dev` 预览，用 `yarn docs:build` 检查构建。
