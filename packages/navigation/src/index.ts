import navigation from './Navigation';

/**
 * Augment this interface via `declare module 'hybrid-navigation'` to enable
 * strongly typed route names, props, and navigation results.
 */
export interface NavigationParamList {}

/**
 * Augment this interface via `declare module 'hybrid-navigation'` to register
 * strongly typed custom container layouts alongside built-in layouts.
 */
export interface CustomLayoutMap {}

const Navigation = navigation;
export default Navigation;

export { RESULT_OK, RESULT_CANCEL } from './Navigation';
export type {
	DispatchParams,
	GlobalSceneLifecycleListener,
	HOC,
	InterceptParams,
	Navigation,
	NavigationInterceptor,
	NavigationSubscription,
	RootLayoutListener,
	SceneLifecycleListener,
} from './Navigation';
export type { NavigationProps } from './NavigationComponentWrap';

export { Navigator } from './Navigator';
export {
	useBeforeRemove,
	useNavigator,
	useSceneExitHandler,
	useSceneState,
	useSceneVisible,
	useVisibleEffect,
} from './hooks';
export type { VisibleEffectCallback } from './hooks';

export {
	isDrawerGraph,
	isScreenGraph,
	isStackGraph,
	isTabsGraph,
	router,
} from './router';
export type { DrawerGraph, ScreenGraph, StackGraph, TabsGraph } from './router';

export { DeepLink } from './DeepLink';

export type {
	BeforeRemoveEvent,
	BeforeRemoveListener,
	BeforeRemoveOptions,
	BeforeRemoveSource,
	BuiltInLayout,
	CancelReason,
	CloseSelfOptions,
	CustomLayout,
	DispatchResult,
	DispatchResultCode,
	Drawer,
	InitialMetrics,
	Layout,
	LayoutMode,
	LeaveAction,
	NavigationResult,
	NavigationSnapshot,
	ResultMap,
	Route,
	RouteConfig,
	RouteGraph,
	RouteHandleResult,
	RouteHandler,
	RouteInfo,
	RouteInterceptor,
	RouteMode,
	RouteName,
	RouteProcessContext,
	RoutePropsOf,
	RouteResultOf,
	SceneExitHandler,
	SceneExitRestoreReason,
	SceneLifecycleState,
	Screen,
	ScreenRoute,
	SetRootOptions,
	Stack,
	Tabs,
} from './Route';

export type {
	BarStyle,
	Color,
	DefaultOptions,
	ImageSource,
	NavigationItem,
	NavigationOption,
	ScreenOrientation,
	ShadowImage,
	TabBarStyle,
	TabItem,
	TabItemInfo,
} from './Options';
