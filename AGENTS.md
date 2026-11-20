# Hybrid Navigation Agent Guide

## Mobile Build/Reload Policy (Debug/Automation)

When running iOS/Android debug or automation tasks:

- If a target is already available and the app can open, do **not** run `yarn ios`/`yarn android`.
- For React Native JS/TS changes, rely on Fast Refresh first.
- If Fast Refresh is stale, reload by relaunching the app (`close` then `open`) before attempting a rebuild.
- Run `yarn ios`/`yarn android` only when the app cannot be opened/installed, when no usable target exists, or after native iOS/Android code changes that require rebuild/reinstall.
- If automation fails with session/device lock conflicts (for example `DEVICE_IN_USE`), resolve the conflict first instead of rebuilding by default.

## 单元测试

- 不要添加单元测试
