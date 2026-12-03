# 容器与导航

本库内置 drawer、tabs、stack、screen 四种布局对象，前三种也被称为容器对象，因为它们可以容纳其它布局对象。

### 声明合并泛型路由（可选）

在任意 `.d.ts` 文件（例如 `src/routes.d.ts`）中扩充 `NavigationParamList`，即可让 `Navigation.registerComponent`、`Screen`、`NavigationProps<Name>`、`useNavigator<Name>()` 与 `navigator.push` / `present` / `showModal` / `redirectTo` 自动推导路由名、入参和返回结果类型：

```ts
import type { ScreenRoute } from 'hybrid-navigation';

declare module 'hybrid-navigation' {
  interface NavigationParamList {
    Home: ScreenRoute;
    Detail: ScreenRoute<{ id: string }, { saved: boolean }>;
  }
}
```

未扩充 `NavigationParamList` 时，所有 API 自动回落为宽松类型（`string` / `Record<string, any>` / `unknown`）。

如果扩展了自定义容器布局（例如 `deck`），可通过声明合并扩充 `CustomLayoutMap` 将其纳入强类型 `Layout` 联合：

```ts
import type { Layout } from 'hybrid-navigation';

declare module 'hybrid-navigation' {
  interface CustomLayoutMap {
    deck: { children: Layout[]; options?: Record<string, any> };
  }
}
```

## Navigation

Navigation 是一个主管导航的单例对象，它有一些静态方法：

### setRoot

`Navigation.setRoot(layout, options?): Promise<DispatchResult>` 设置应用的 UI 层级。

hybrid-navigation 一共有内置四种布局: screen, stack, tabs 以及 drawer。最简单的布局只有一个页面，我们用 screen 来表示，它不可以包含其它布局对象。

```js
Navigation.setRoot({
  screen: {
    moduleName: 'Navigation', // required
    props: {},
    options: {},
  },
});
```

screen 布局对象有三个属性，分别是 moduleName, props, options，其中 moduleName 是必须的，它就是我们上面注册的那些模块名，props 是我们要传递给该页面的初始属性，options 的类型是 `NavigationItem`，通常不会设置这个参数，而是通过[页面样式](./style.md#页面样式)来定制页面样式。

如果需要使用 push 或 pop 等导航功能在不同页面之间进行切换，那么我们需要 stack。

stack 布局对象有两个属性，分别是 children, options，其中 children 是必须的，它是一个表示布局对象的数组，options 用来配置 stack 的其它属性，暂时没有什么用。

```js
Navigation.setRoot({
  stack: {
    children: [{ screen: { moduleName: 'Navigation' } }], // required
    options: {},
  },
});
```

> :exclamation: **注意：stack 中 不可嵌套 stack**

如果我们需要像微信那样，底部有几个 tab 可以切换，那么我们需要用到 tabs。

tabs 布局对象有 children, options 两个属性，其中 children 是必须的，它是一个表示布局对象的数组，options 用来配置 tabs 的其它属性。

```javascript
Navigation.setRoot({
  tabs: {
    children: [
      {
        stack: {
          children: [{ screen: { moduleName: 'Navigation' } }],
        },
      },
      {
        stack: {
          children: [{ screen: { moduleName: 'Options' } }],
        },
      },
    ],
    options: {
      selectedIndex: 1, // 默认选中的 tab
    },
  },
});
```

tabs 内置原生底部 TabBar，支持标题、选中/未选中图标、未读消息数与小红点提示，可通过 `Navigation.updateTabBar` 与 `Navigation.setTabItem` 动态更新。

抽屉(drawer) 起源于 Android，不过我们在 iOS 也支持了它。

drawer 布局对象有 children, options 两个属性，其中 children 是必须的，它是一个表示布局对象的数组，长度必须为 2. options 用来配置 drawer 的其它属性。

```js
Navigation.setRoot({
  drawer: {
    children: [
      {
        stack: {
          children: [{ screen: { moduleName: 'Navigation' } }],
        },
      },
      {
        screen: { moduleName: 'Menu' },
      },
    ],
    options: {
      maxDrawerWidth: 240, // Menu 的最大宽度
      minDrawerMargin: 60, // Menu 右侧需要预留的最小空间
      menuInteractive: true, // 是否可以通过手势打开 menu
    },
  },
});
```

至此，四种内置布局就已经介绍完成了，我们也可以自定义布局（容器）和导航，[deck](https://github.com/listenzz/hybrid-navigation-deck) 就是一个自定义容器，不过这是比较高级的话题了。

::: tip
可以先通过 `Navigation.setRoot` 设置一个入口页面，然后根据应用状态再次调用 `Navigation.setRoot` 决定要进入哪个页面。
:::

::: tip
`Navigation.setRoot` 还接受第二个可选参数 `{ stickyAndroid?: boolean }`，用来决定 Android 按返回键退出 app 后再次打开时，是否恢复到首次将 `stickyAndroid` 设为 `true` 时的那个 layout。通常用来决定重新打开时要不要走闪屏逻辑。
:::

### addRootLayoutUpdateListener

`Navigation.addRootLayoutUpdateListener(willSetRoot?, didSetRoot?): NavigationSubscription` 监听 `setRoot` 的调用，支持多订阅，通过返回的 `subscription.remove()` 取消监听。

### dispatch

`Navigation.dispatch(sceneId, action, params?): Promise<DispatchResult>` 派发导航操作，返回结构化结果对象 `{ ok: boolean; code: DispatchResultCode; message?: string; sceneId?: string }`。

`DispatchResultCode` 取值包括：`'ok' | 'intercepted' | 'scene_not_found' | 'already_presenting' | 'covered' | 'not_ready' | 'superseded' | 'invalid_action' | 'host_unavailable'`。

通过 `Navigation.dispatch` 打开页面时，`push`、`redirectTo`、`present`、`showModal` 及对应的布局打开命令会在成功结果里返回新场景的 `sceneId`。即使同一页面打开多次，也可以用 `Navigator.of(sceneId).closeSelf()` 定向关闭相应实例。`navigator.present()` 等待页面关闭后仍返回业务结果。

大多数导航操作，譬如 `push`、`pop` 都是转发给该方法完成，也可以直接使用，尤其是自定义了容器和导航之后。

```js
// 两者都会触发 push 导航动作（sceneId 来自当前页面 props）。
// 区别在返回值：dispatch 返回 Promise<DispatchResult>；navigator.push 返回 Promise<NavigationResult<T>>。
Navigation.dispatch(sceneId, 'push', { moduleName: 'Profile' });
navigator.push('Profile');
```

### addInterceptor

`Navigation.addInterceptor(interceptor): NavigationSubscription` 拦截 JS 派发的 `dispatch` 操作（可注册多个，按注册顺序短路执行，调用 `subscription.remove()` 取消），可插入登录校验、埋点等横切面逻辑。

> 说明：用户直接点击原生底部 TabBar 切换页签不经过 JS 拦截器；仅主动调用 `navigator.switchTab` 或 `Navigation.dispatch(sceneId, 'switchTab', ...)` 时会触发 `switchTab` 拦截。

**类型：**

```ts
type NavigationInterceptor = (
  action: string,
  params: { sceneId: string; from?: string | number; to?: string | number; props?: object },
) => boolean | Promise<boolean>;
```

- 回调返回 `true` 表示拦截该操作，不再执行默认导航；返回 `false` 表示不拦截。
- `params.sceneId`：发起操作的页面 ID，可用 `Navigator.of(params.sceneId)` 获取其 navigator。
- `params.from` / `params.to`：多数情况下为模块名（moduleName）；当 `action === 'switchTab'` 时，`from` 为当前 tab 索引，`to` 为调用方指定的目标 key 或索引（从 0 开始）。
- `params.props`：跳转时携带的 props（如 push/present 的第二个参数）。

```js
const subscription = Navigation.addInterceptor((action, params) => {
  console.info(`action:${action}`, params);
  // 例如：目标页需登录时重定向到登录页
  // if (params.to === 'Profile' && !isLoggedIn()) {
  //   Navigation.dispatch(params.sceneId, 'push', { moduleName: 'Login', ... });
  //   return true;
  // }
  return false;
});
```

### currentRoute

`Navigation.currentRoute(): Promise<Route | null>` 获取当前可见页面的路由信息。

```js
import Navigation, { Navigator } from 'hybrid-navigation';

const route = await Navigation.currentRoute();

// {
//   sceneId: 'xxxxxxxx',
//   moduleName: 'Name',
//   mode: 'modal',       // 'modal' | 'present' | 'normal'
//   presentingId: null,   // 若由 present/showModal 打开，则为发起方的 sceneId
//   requestCode: 0
// }

if (route) {
  const navigator = Navigator.of(route.sceneId);
}
```

等价于先取路由再拿 navigator：`const navigator = await Navigator.current()`。

### navigationSnapshot

`Navigation.navigationSnapshot()` 在同一次原生 UI 线程读取中返回根布局版本 `rootGeneration`、当前页 `currentRoute` 和从根到顶层排列的 `layers`。只查询当前页可继续使用 `Navigation.currentRoute()`。

```ts
const { rootGeneration, currentRoute, layers } = await Navigation.navigationSnapshot();
```

`layers` 是一个数组，结构示例：

```js
[
  {
    layout: 'tabs',
    sceneId: 'tabs-scene-id',
    mode: 'normal',
    selectedIndex: 0,
    children: [
      {
        layout: 'stack',
        sceneId: 'stack-scene-id',
        mode: 'normal',
        children: [
          {
            layout: 'screen',
            sceneId: '36d60707-...',
            moduleName: 'Navigation',
            mode: 'normal',
          },
        ],
      },
    ],
  },
];
```

深链逐层退场，每次关闭后重读快照。根布局在退场期间更换时，旧请求以 `superseded` 结束。

### isSceneCovered

`await Navigation.isSceneCovered(sceneId)` 查询页面在当前导航快照中是否被遮挡。以下任一情况返回 `true`：

- 页面所在层上方还有通过 `present` 或 `showModal` 打开的层。
- 页面所在分支在某个祖先 Stack 中，上方还有其他页面。
- 页面位于未选中的 Tab 中。

页面未被遮挡、快照中找不到该 `sceneId` 或读取快照失败时，均返回 `false`。需要确认页面的生命周期状态时，使用 `Navigation.getSceneState(sceneId)`。

### routeGraph

`Navigation.routeGraph()` 已弃用，兼容返回 `(await Navigation.navigationSnapshot()).layers`。

## Navigator

**Navigation** 是应用级单例：负责 setRoot、setDefaultOptions、registerComponent 等全局配置，以及 currentRoute、navigationSnapshot、updateOptions(sceneId, ...) 等按 sceneId 的查询与更新。

**Navigator** 则是与**单个页面**绑定的导航对象，负责该页面的 push、pop、present

每个注册页面会收到自己的 `navigator`（通过 props 或 `useNavigator()`），也可通过 `Navigator.of(sceneId)`、`Navigator.current()` 根据 sceneId 或当前页获取。

Navigator 有以下静态（类）方法和实例方法：

### of

`Navigator.of(sceneId): Navigator` 接受 `sceneId` 作为参数，返回一个已经存在的 `Navigator` 实例

```js
this.props.navigator === Navigator.of(this.props.sceneId);
// true
```

### find

`Navigator.find(moduleName): Promise<Navigator | undefined>` 接受 `moduleName` 作为参数；页面存在时返回对应 `Navigator`，否则返回 `undefined`。

有时候，你想知道某个页面存不存在，这个方法就很方便了。

### current

`Navigator.current(): Promise<Navigator | undefined>` 返回当前可见页面对应的 navigator。

```js
const navigator = await Navigator.current();
this.props.navigator === navigator; // true
```

下面，我们开始介绍实例方法：

## Screen

screen 是最基本的页面，它用来表示通过 `Navigation.registerComponent` 注册的组件。它有一些基本的导航能力，所有容器均继承了这些能力。

### present

`present(moduleName, props?, options?): Promise<NavigationResult<T>>` 是一种模态交互方式，类似于 Android 的 `startActivityForResult`，要求被 present 的页面返回结果给发起 present 的页面。在 iOS 中，present 表现为从底往上弹出界面。

比如 A 页面 `present` 出 B 页面

```js
// A.js
navigator.present('B');
```

B 页面通过 `setResult`返回结果给 A 页面

```js
// B.js
navigator.setResult(RESULT_OK, { text: 'greeting' });
navigator.dismiss();
```

**注意：仅支持返回可以序列化为 json 的对象，不支持函数**

A 页面通过实现 `async-await` 的方式来接收结果

```js
// A.js
const result = await navigator.present('B');
if (result.status === 'ok') {
  this.setState({ text: result.data?.text || '', error: undefined });
}
```

A 在 present B 时，可以通过第二个参数传值给 B

```js
// A.js
navigator.present('B', {});
```

B 页面可以通过 `props` 来获取传递的值

::: warning

**第二个参数仅支持可以序列化为 json 的对象，不支持函数**

:::

有些时候，比如选择一张照片，我们先要跳到相册列表页面，然后进入某个相册选择相片返回。这也是没有问题的。

A 页面 `present` 出相册列表页面

```javascript
//A.js
navigator.present('AlbumList');
```

相册列表页面 `push` 到某个相册

```javascript
// AlbumList.js
navigator.push('Album');
```

在相册页面选好相片后返回结果给 A 页面

```javascript
// Album.js
navigator.setResult(RESULT_OK, { uri: 'file://...' });
navigator.dismiss();
```

A 页面通过实现 `async-await` 的方式来接收结果（略）。

### presentLayout

`presentLayout<T>(layout: Layout): Promise<NavigationResult<T>>` present 的加强版，通过传递一个布局对象，用来 present UI 层级比较复杂的页面，同样使用 dismiss 来关闭。

```js
// A.js
navigator.presentLayout({
  stack: {
    children: [{ screen: { moduleName: 'B' } }],
  },
});
```

以上效果实际等同于：

```js
// A.js
navigator.present('B');
```

也就是说，`present(moduleName)` 等价于 present 一个以该页面为根的子 stack，目标组件会嵌套在 stack 中。

### setResult

`setResult(resultCode, data): void` 设置返回结果。结果会延迟到页面关闭时传递，因此在页面关闭之前，可以多次调用，以最后一次调用为准。

在调用 `dismiss`、`hideModal`、`pop` 等关闭页面的方法后，结果会被传递到目标页面。

### closeSelf

`navigator.closeSelf({ result: { code: RESULT_OK, data } })` 关闭当前场景并在退场时回传结果。栈内页面退回上一页，呈现层的根页面关闭该呈现层。省略 `result` 时沿用页面已设置的结果。

上层弹层或同栈新页面遮挡目标时，调用立即返回 `{ ok: false, code: 'covered' }`，之前设置的结果仍然有效。对应用根页调用会返回 `invalid_action`。

### useSceneExitHandler

自绘弹层可以用 `useSceneExitHandler({ onExit, onRestore, exitTimeoutMs })` 为当前页面的 `closeSelf()` 注册退场动画。`onExit` 返回的 Promise 应在动画结束时 resolve。导航库会等待它完成，再向原生提交关闭命令和结果。异步动画默认超时 1200 毫秒。

开始时已被遮挡会直接返回 `covered`。动画中断或超时时会调用可选的 `onRestore('exit_error')` 并返回 `invalid_action`；动画完成后原生拒绝关闭时，`onRestore` 收到对应的失败码。同一场景在退场期间再次调用 `closeSelf()` 会复用第一次关闭及其结果参数。

### useBeforeRemove

页面有未保存的编辑时，可以用 `useBeforeRemove(enabled, listener, options?)` 在离开前确认。监听器调用 `event.proceed()` 后继续原动作。取消时直接返回，发起该命令的一方收到 `intercepted`。

```tsx
useBeforeRemove(hasUnsavedChanges, async event => {
  const leave = await confirmDiscardChanges(); // 业务确认框，返回 Promise<boolean>
  if (leave) await event.proceed();
});
```

`event.source` 区分系统返回（`back`）、当前页面主动离开（`self`）和外部命令（`external`）。可以用 `options.actions` 筛选 `back`、`pop`、`popTo`、`popToRoot`、`redirectTo`、`dismiss`、`hideModal` 或 `close`。同一事件重复调用 `proceed()` 只续行一次。多页退栈时，从栈顶开始依次询问将被移除页面上的守卫。

页面外可调用 `Navigation.addBeforeRemoveListener(sceneId, listener, options?)`，用返回值的 `remove()` 取消注册。业务已自行确认时，可调用 `navigator.closeSelf({ bypassBeforeRemove: true })`。Android 根页面退出应用仍由宿主处理。

### dismiss

`dismiss(): Promise<DispatchResult>` 关闭 `present` 出来的页面，如果该页面是容器，可以在容器的任何子页面调用此方法。

::: warning
**在调用 `navigator.dismiss` 后，该 navigator 将会失效，不要再使用该 navigator 执行任何导航操作。**
:::

### showModal

`showModal(moduleName, props?, options?): Promise<NavigationResult<T>>`

将 React.Component 作为 Modal 显示，用来取代官方的 `Modal` 组件，比较适合做透明弹窗。

`showModal` 的底层实现和 present 基本相同。类似于 iOS 上 `UIModalPresentationOverFullScreen` 和 `UIModalPresentationCurrentContext` 的区别。

```javascript
navigator.showModal('ReactModal');
```

可以通过第二个参数来给 modal 传递属性：

```javascript
navigator.showModal('ReactModal', { x: '123' });
```

modal 通过 `props` 来获取传递过来的属性

modal 在关闭前通过以下方式设置返回值：

```js
navigator.setResult(resultCode, data);
navigator.hideModal();
```

目标页面（即将 modal 显示出来的页面）可以通过 `async-await` 的方式来接收结果：

```js
const result = await navigator.showModal('ReactModal');
```

::: warning
如果遭遇到 Android 生命周期噩梦，请使用 `React.Context` 或 `Redux` 等方案来获取结果。
:::

### showModalLayout

`showModalLayout<T>(layout: Layout): Promise<NavigationResult<T>>` showModal 的加强版，可以将布局对象作为 Modal 显示，同样使用 hideModal 来关闭。

### hideModal

`hideModal(): Promise<DispatchResult>` 隐藏作为 Modal 显示的页面，如果 Modal 是一个容器，可以在该容器的任何子页面调用此方法。

::: warning
**在调用 `navigator.hideModal` 后，该 navigator 将会失效，不要再使用该 navigator 执行任何导航操作。**
:::

## Stack

stack 以栈的方式管理它的子页面，它支持 `push`、`pop` 等操作。

### push

`push(moduleName, props?, options?): Promise<NavigationResult<T>>` 打开一个新的页面，等同于 iOS 的 push 操作。

由 A 页面跳转到 B 页面。

```js
// A.js
navigator.push('B');
```

可以通过第二个参数来传值给 B 页面，B 页面通过 `props` 来访问传递过来的值。

```js
// A.js
navigator.push('B', {...});
```

::: warning
第二个参数只支持可以序列化为 json 的对象，不支持函数
:::

### pushLayout

`pushLayout<T>(layout: Layout): Promise<NavigationResult<T>>` push 加强版，通过传递一个布局对象，展示 UI 层级比较复杂的页面。

### pop

`pop(): Promise<DispatchResult>` 返回到前一个页面。比如你由 A 页面 `push` 到 B 页面，现在想返回到 A 页面。

```js
// B.js
navigator.pop();
```

### popTo

`popTo(moduleNameOrSceneId: RouteName | string, inclusive: boolean = false): Promise<DispatchResult>` 返回到之前的指定页面（支持传入模块名或 `sceneId`）。比如你由 A 页面 `push` 到 B 页面，由 B 页面 `push` 到 C 页面，由 C 页面 `push` 到 D 页面，现在想返回 B 页面，只需要 `popTo('B')` 即可。

`inclusive` 参数表示是否包含目标页面本身。如果设置为 `true`，会将目标页面也出栈；如果设置为 `false`（默认值），则保留目标页面。

从 B 页面跳到 C 页面

```js
// B.js
navigator.push('C');
```

从 C 页面跳到 D 页面

```js
// C.js
navigator.push('D');
```

现在想从 D 页面返回到 B 页面

```js
// D.js
navigator.popTo('B');
```

### popToRoot

`popToRoot(): Promise<DispatchResult>` 返回到 Stack 根页面。比如 A 页面是根页面，由 A 页面 `push` 到 B 页面，由 B 页面 `push` 到 C 页面，由 C 页面 `push` 到 D 页面，现在想返回到根部，也就是 A 页面：

```js
// D.js
navigator.popToRoot();
```

`pop`, `popTo`, `popToRoot` 也可以通过 `navigator.setResult(RESULT_OK, {...})`返回结果给目标页面，目标页面通过 `async-await` 来接收结果。

### redirectTo

`redirectTo(moduleName, props?, options?): Promise<DispatchResult>` 用指定页面取代当前页面，比如当前页面是 A，想要替换成 B

```js
// A.js
navigator.redirectTo('B');
```

现在 stack 里没有 A 页面了，被替换成了 B。

又比如 stack 里有 A, B, C 三个页面，现在想要让 B, C 出栈，并且让 D 入栈

找到 B 页面的 navigator，调用 `navigator.redirectTo('D')` 方法即可

```js
// C.js
const navigator = await Navigator.find('B');
if (navigator) {
  navigator.redirectTo('D');
}
```

现在 stack 里有 A, D 两个页面。

### isStackRoot

`isStackRoot(): Promise<boolean>` 判断一个页面是否所在 stack 的根页面，返回值是一个 Promise.

```js
useEffect(() => {
  navigator.isStackRoot().then(isRoot => {
    if (isRoot) {
      console.log('this page is stack root');
    }
  });
}, [navigator]);
```

## Tabs

tabs 支持以下导航操作

### switchTab

`switchTab(indexOrKey: number | string, popToRoot: boolean = false): Promise<DispatchResult>` 切换到指定 Tab

```js
navigator.switchTab(1);
navigator.switchTab('messages');
```

为每个 Tab 根页面的 `tabItem.key` 指定同组内唯一的非空字符串。切换时找不到该 key 会返回 `scene_not_found`。更新角标也可使用 `navigator.setTabItem({ key: 'messages', badge: { hidden: false, dot: true } })`。

该方法还接受第二个参数，是个布尔值，用来控制在切换到其它 Tab 时，当前 Tab (该 Tab 是个 Stack) 要不要重置到根页面，默认是 false.

```javascript
// 当前 Tab 会调用 popToRoot
navigator.switchTab(1, true);
```

## Drawer

drawer 支持以下导航操作

### toggleMenu

`toggleMenu(): Promise<DispatchResult>` 切换抽屉的开关状态

```js
navigator.toggleMenu();
```

### openMenu

`openMenu(): Promise<DispatchResult>` 打开抽屉

```js
navigator.openMenu();
```

### closeMenu

`closeMenu(): Promise<DispatchResult>` 关闭抽屉

```js
navigator.closeMenu();
```

### setMenuInteractive

`setMenuInteractive(enabled: boolean): Promise<DispatchResult>` 启用或禁用抽屉的边缘滑动手势（v5.0 起纳入 `DrawerNavigator` 命令分发，不再通过 `NativeGarden` 调用）。

```js
await navigator.setMenuInteractive(false);
```

### 页面与 TabBar 样式便捷方法

`Navigator` 同样提供按当前页面 `sceneId` 转发的样式便捷方法：

- `navigator.updateOptions(options): void`
- `navigator.updateTabBar(options): void`
- `navigator.setTabItem(item): void`

## 注意事项

- **永远不可能在 modal 之上再 present 一个页面**

  譬如 A 是个 modal，那么不可能在它上面执行 `navigator.present` 操作。

  譬如 A 是个普通页面(非 modal)，它通过 `navigator.showModal` 显示 B，那么在 B 被关闭前，A 不能通过 `navigator.present` 显示 C。

- **如果一个页面已经 present 出一个页面，那么在该页面未关闭之前，它不能再 present 出另一个页面。**

  譬如 A 是个普通页面(非 modal)，它通过 `navigator.present` 显示 B，那么在 B 被关闭前，A 不能通过 `navigator.present` 显示 C。

- **如果一个页面已经 show 出一个 modal，那么在该 modal 未关闭之前，它不能再 show 出另一个 modal。**

  譬如 A (可以是 modal)，它通过 `navigator.showModal` 显示 B，那么在 B 被关闭前，A 不能通过 `navigator.showModal` 显示 C。

- **在调用 `dismiss` 、`hideModal`、`pop`、`popTo`、`popToRoot` 或者 `redirectTo` 后，该 navigator 将会失效，不要再使用该 navigator 执行任何导航操作。**

  ```javascript
  navigator.hideModal();
  // 下面这行代码不会生效
  navigator.present('XXX');
  ```

  一个变通的办法是使用 `Navigator.current`

  ```javascript
  navigator.hideModal();
  // 使用 modal 隐藏后出现的页面的 navigator
  const current = await Navigator.current();
  current.present('XXX');
  ```

- 如果由于某些原因，需要**在页面之外**执行导航操作，可以使用 `router`，它会自动获取合适的 navigator 来执行操作，必要时关闭一些页面（内部按串行队列执行，避免并发跳转交错）。

  `router.open(path, props = {}, options = {}): Promise<DispatchResult>`

  ```js
  const result = await router.open('/path/to/Foo');
  ```

  使用 router，在通过 `Navigation.registerComponent` 注册模块时，需要传递第三个参数，详情请查看[路由注册](./deeplink.md#注册)

  如果需要从第三方应用(譬如浏览器)打开 App 指定页面，则需要使用 [DeepLink](./deeplink.md)。

  > 在应用内使用 `router.open` 并不需要激活 DeepLink，也不需要配置 schema
