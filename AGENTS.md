# Hybrid Navigation Agent Guide

## 移动端构建与重载

- 调试示例应用时，修改 JS / TS 代码优先依赖 Fast Refresh，失效时先重开应用；仅在应用未安装、无法打开或修改原生代码时重新执行 `yarn ios` / `yarn android`。
- 安装或更新 iOS Pods 时使用项目 Bundler 锁定的 CocoaPods，执行 `bundle exec pod install --project-directory=ios`（缺少 gem 时先执行 `bundle install`），不要直接调用全局 `pod`。

## 库代码校验

- 根目录是示例应用，发布的 npm 包位于 `packages/navigation/`。示例在开发期直接消费 `packages/navigation/src/`，修改库源码后除运行根 `yarn tsc` / `yarn lint` 外，还应运行 `yarn --cwd packages/navigation build` 检查产物与类型声明。
- 修改 `packages/navigation/src/NativeNavigation.ts`（TurboModule Spec）后，需重新执行原生构建以触发 Codegen（iOS 需重新执行 `bundle exec pod install --project-directory=ios`）。

## 单元测试

- 不要添加单元测试。

## 文档维护

- 版本兼容范围维护在 `docs/README.md`（发布包依赖下限以 `packages/navigation/package.json` 为准），示例版本与运行命令维护在 `docs/example.md`，双端公共宿主配置维护在 `docs/host-setup.md`。
- 公开 API 变更时同步更新对应主题页；跨版本替换写入迁移指南，发布记录写入 `CHANGELOG.md`。
- 新增或移动主题页时，同步更新 `docs/README.md` 与 `docs/.vuepress/config.js` 侧栏并检查链接；站内使用相对 Markdown 链接，`packages/navigation/README.md` 使用完整 GitHub 链接。修改文档后运行 `yarn docs:build` 检查构建。
