# Hybrid Navigation 使用指南

首次接入时，先确定谁负责创建根布局。这决定了页面注册完成后，是在 JavaScript 中调用 `Navigation.setRoot`，还是由原生宿主打开第一个 RN 页面。

## 开始接入

| 项目场景 | 指南 |
| --- | --- |
| RN 管理首页、Tab 或导航栈 | [在 RN 项目中注册页面并设置根布局](./integration-react.md) |
| 原生宿主保留导航入口，按需打开 RN 业务页面 | [为原生项目添加 RN 模块](./integration-native.md) |
| 配置双端共用的 React Host、Activity 或窗口 | [Android 与 iOS 宿主配置](./host-setup.md) |
| 想先在设备上观察效果 | [运行示例应用](./example.md) |

## 版本兼容

| 导航库版本 | React Native | 架构 |
| --- | --- | --- |
| 5.x | ≥ 0.83，React ≥ 19.2 | 新架构 |
| 3.x、4.x | ≥ 0.83 | 新架构 |
| 2.x | < 0.82 | 旧架构 |

本文档跟随仓库主分支。使用已发布版本时，可按所安装版本的 Git 标签查看对应文档。示例应用的工具链和依赖见[示例环境](./example.md#开发环境)。

## 导航与页面

| 要解决的问题 | 阅读章节 |
| --- | --- |
| 组合 Stack、Tabs 和 Drawer，选择页面跳转或关闭命令 | [容器与导航](./navigation.md) |
| 在 RN 和原生之间传参，区分确认、取消与拦截 | [页面传值与返回结果](./pass-and-return-value.md) |
| 页面出现时订阅事件，隐藏时清理 | [生命周期与可见性](./lifecycle.md) |
| 配置状态栏、屏幕方向、Tab 图标和角标 | [设置样式](./style.md) |
| 从 URL 打开页面，配置依赖页面与路径拦截 | [DeepLink](./deeplink.md) |

## 调试与升级

- 查看导航快照、处理 Android 返回键或跨页面共享状态，见[常见问题](./qa.md)。
- 从 v4 升级时，按[迁移指南](./migration-v5.md)核对破坏性变更。已有 5.x 项目可直接核对 [5.3.0 类型与可见性变更](./migration-v5.md#从较早的-v5-版本升级)。逐版本的改动见[更新记录](https://github.com/listenzz/hybrid-navigation/blob/master/CHANGELOG.md)。
