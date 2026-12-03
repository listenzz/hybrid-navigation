# Hybrid Navigation Agent Guide

## Mobile Build/Reload Policy (Debug/Automation)

When running iOS/Android debug or automation tasks:

- If a target is already available and the app can open, do **not** run `yarn ios`/`yarn android`.
- For React Native JS/TS changes, rely on Fast Refresh first.
- If Fast Refresh is stale, reload by relaunching the app (`close` then `open`) before attempting a rebuild.
- Run `yarn ios`/`yarn android` only when the app cannot be opened/installed, when no usable target exists, or after native iOS/Android code changes that require rebuild/reinstall.

## 单元测试

- 不要添加单元测试

## 文档维护

- 根 README 和 npm 包 README 提供接入入口。版本兼容范围维护在 `docs/README.md`，发布包的依赖下限以 `packages/navigation/package.json` 为准。仓库示例的版本和运行命令维护在 `docs/example.md`。
- 两条接入指南分别说明 JS 和原生如何设置根布局，公共原生接线维护在 `docs/host-setup.md`。公开 API 变更时，同步更新对应主题页。跨版本替换写入迁移指南，发布记录写入 `CHANGELOG.md`。
- 新增或移动主题页时，同步更新文档首页和 `docs/.vuepress/config.js` 的侧栏，检查原有页面与章节链接。站内使用相对 Markdown 链接，npm README 使用可在包页面打开的完整链接。文档站可用 `yarn docs:dev` 预览，用 `yarn docs:build` 检查构建。
