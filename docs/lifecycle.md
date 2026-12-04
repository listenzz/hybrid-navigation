# 生命周期与可见性

v5.0 在双端引入单一事实来源的 **Scene Lifecycle FSM**（场景生命周期状态机），通过统一的 `onSceneStateChange` 事件驱动 `useSceneState`、`useSceneVisible`、`useVisibleEffect`、`navigator.lifecycleState` 与待结算结果的自动清理。

## 场景生命周期状态

```ts
type SceneLifecycleState =
  | 'created'
  | 'visible'
  | 'invisible'
  | 'destroyed';
```

- `created`：初始状态（原生视图挂载与首帧渲染门控在原生 FSM 内部完成，不再跨端广播中间态）
- `visible`：页面处于应用内当前活跃层级（栈顶、激活 Tab 或顶层弹层）且对用户可见
- `invisible`：页面被导航切换/覆盖、移出当前显示层级、或触发 Reload
- `destroyed`：原生页面已销毁，自动结算该页面下未完成的等待结果（`reason: 'unmounted'`）并清理监听

> 说明：`visible` / `invisible` 仅反映页面在**应用内导航层级**中的显示与隐藏，双端在应用退至后台与返回前台时不会触发 `invisible` / `visible` 变化（与 v4 保持一致）。如需监听应用前后台切换，请使用 React Native 的 `AppState`。

## iOS 可见通知时序

iOS 状态机在首次 React 渲染完成、页面开始出现、视图已挂载到窗口且宽高有效后，于下一主队列轮次完成窗口、控制器与 React 根视图的待处理布局并迁移到 `visible`。渲染与挂载顺序不影响重试，同一次出现只通知一次；交互式侧滑取消、页面离开或 Reload 会自动收口状态，确保 `visible` 与 `invisible` 严格配对。

可见通知不代表转场动画结束或异步方向切换完成，也不保证业务子组件已消费安全区测量；依赖这些状态的页面仍需等待对应状态就绪。合法的零安全区不阻止通知，不使用固定毫秒延时。

## useSceneState

订阅当前页面的完整 FSM 状态（返回 `SceneLifecycleState`）：

```tsx
import { Text } from 'react-native';
import { useSceneState } from 'hybrid-navigation';

function MyScreen() {
  const sceneState = useSceneState();
  return <Text>State: {sceneState}</Text>;
}
```

## useSceneVisible

订阅当前页面是否可见（返回 `boolean`），仅 `visible` 时为 `true`，`created`、`invisible`、`destroyed` 均为 `false`。相比 `useSceneState() === 'visible'`，它只在 `false ↔ true` 切换时触发重渲染，适合参与多条件 `useEffect`、传给子 Hook 或控制渲染。

```tsx
import { Text } from 'react-native';
import { useSceneVisible } from 'hybrid-navigation';

function MyScreen() {
  const visible = useSceneVisible();
  return <Text>{visible ? '可见' : '不可见'}</Text>;
}
```

## useVisibleEffect

在函数组件中监听**当前页面**的显示与隐藏：页面变为可见时执行回调，返回的清理函数在页面变为不可见时执行。

```tsx
import { View } from 'react-native';
import { useVisibleEffect } from 'hybrid-navigation';

function MyScreen() {
  useVisibleEffect(() => {
    console.log('页面可见');
    return () => console.log('页面不可见');
  });
  return <View>...</View>;
}
```

注意：`useVisibleEffect` 内部依赖 `useNavigator()`，因此必须在已挂载到 hybrid-navigation 的页面组件内使用（即通过 `Navigation.registerComponent` 注册的、被 `withNavigationItem` 等包裹的组件）。

## useNavigator

获取当前页面对应的 `Navigator` 实例（与 props 中的 `navigator` 一致），用于在无法从 props 拿到 navigator 的深层子组件中执行导航。配合 `NavigationParamList` 可显式指定当前路由泛型以获得 `setResult` 类型提示：

```tsx
import { Button } from 'react-native';
import { useNavigator } from 'hybrid-navigation';

function Child() {
  const navigator = useNavigator<'Home'>();
  return (
    <Button onPress={() => navigator.push('Detail', { id: '42' })} title="进入详情" />
  );
}
```

仅在已注册的页面组件及其子组件树内有效。

## 高级：按 sceneId 或全局监听 FSM 状态

```ts
import Navigation from 'hybrid-navigation';

const sub = Navigation.addLifecycleListener(sceneId, (state, prevState) => {
  console.log(`${prevState} -> ${state}`);
});
sub.remove();

const globalSub = Navigation.addGlobalLifecycleListener((sceneId, state, prevState) => {
  console.log(`${sceneId}: ${prevState} -> ${state}`);
});
globalSub.remove();

// 同步查询当前状态
const currentState = Navigation.getSceneState(sceneId);
```

## 从旧可见性 API 迁移

| 旧入口 | 当前入口 |
| --- | --- |
| `navigator.visibility` | `navigator.lifecycleState`，只判断可见时使用 `navigator.lifecycleState === 'visible'` |
| `Navigation.addVisibilityEventListener(sceneId, listener)` | `Navigation.addLifecycleListener(sceneId, listener)` |
| `Navigation.addGlobalVisibilityEventListener(listener)` | `Navigation.addGlobalLifecycleListener(listener)` |

旧读数 `pending` 对应 `created`，旧读数 `invisible` 包含 `invisible` 和 `destroyed`。生命周期监听会收到完整状态。统计可见时长时，在进入 `visible` 时开始计时，在从 `visible` 转到 `invisible` 或 `destroyed` 时结束。组件内可直接使用 `useVisibleEffect()`，在隐藏、直接销毁或组件卸载时执行对应的清理函数。
