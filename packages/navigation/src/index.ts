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

export { RESULT_OK, RESULT_CANCEL, RESULT_BLOCK } from './Navigation';
export type {
	DispatchParams,
	GlobalSceneLifecycleListener,
	GlobalVisibilityEventListener,
	HOC,
	InterceptParams,
	Navigation,
	NavigationInterceptor,
	NavigationSubscription,
	ResultType,
	RootLayoutListener,
	SceneLifecycleListener,
	VisibilityEventListener,
} from './Navigation';
export { withNavigationItem } from './NavigationComponentWrap';
export type { NavigationProps } from './NavigationComponentWrap';

export * from './Navigator';
export * from './hooks';
export * from './router';
export * from './DeepLink';
export * from './Route';
export * from './Options';
