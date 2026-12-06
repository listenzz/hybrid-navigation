import type { NavigationItem } from './Options';
import type { CustomLayoutMap, NavigationParamList } from './index';

export type SceneLifecycleState = 'created' | 'visible' | 'invisible' | 'destroyed';

export type DispatchResultCode =
	| 'ok'
	| 'intercepted'
	| 'scene_not_found'
	| 'already_presenting'
	| 'covered'
	| 'not_ready'
	| 'superseded'
	| 'invalid_action'
	| 'host_unavailable';

export interface DispatchResult {
	ok: boolean;
	code: DispatchResultCode;
	message?: string;
	sceneId?: string;
}

export type SceneExitRestoreReason = DispatchResultCode | 'exit_error';

export interface SceneExitHandler {
	onExit: () => void | Promise<void>;
	onRestore?: (reason: SceneExitRestoreReason) => void;
	/** Optional timeout in milliseconds for async onExit(); defaults to 1200ms. */
	exitTimeoutMs?: number;
}

export interface CloseSelfOptions<T extends ResultMap = ResultMap> {
	bypassBeforeRemove?: boolean;
	result?: { code: number; data?: T | null };
}

export type LeaveAction =
	| 'back'
	| 'pop'
	| 'popTo'
	| 'popToRoot'
	| 'dismiss'
	| 'close'
	| 'redirectTo';

export type BeforeRemoveSource = 'back' | 'self' | 'external';

export interface BeforeRemoveEvent {
	sceneId: string;
	action: LeaveAction;
	source: BeforeRemoveSource;
	proceed: () => Promise<DispatchResult>;
}

export interface BeforeRemoveOptions {
	actions?: LeaveAction[];
}

/**
 * Before-remove guard listener.
 * Call `await event.proceed()` before returning to allow leaving.
 * Async confirmations must be awaited inside the listener; calling `event.proceed()` after
 * the listener has settled without proceeding is ignored and resolves to `intercepted`.
 */
export type BeforeRemoveListener = (event: BeforeRemoveEvent) => void | Promise<void>;

export interface InitialMetrics {
	insets: {
		top: number;
		right: number;
		bottom: number;
		left: number;
	};
	frame: {
		x: number;
		y: number;
		width: number;
		height: number;
	};
}

export interface SetRootOptions {
	stickyAndroid?: boolean;
}

export type CancelReason = 'dismissed' | 'unmounted' | 'root_reset';

export type NavigationResult<T = unknown> =
	| { status: 'ok'; code: number; data: T | null }
	| { status: 'cancel'; code: 0; reason: CancelReason }
	| { status: 'blocked'; reason: DispatchResultCode };

export type ScreenRoute<
	Props extends Record<string, any> = Record<never, never>,
	Result = unknown,
> = {
	props: Props;
	result: Result;
};

export type HasTypedRoutes = keyof NavigationParamList extends never ? false : true;

export type RouteName = HasTypedRoutes extends true
	? Extract<keyof NavigationParamList, string>
	: string;

type RawRouteEntry<Name extends string> = Name extends keyof NavigationParamList
	? NavigationParamList[Name]
	: ScreenRoute<Record<string, any>, unknown>;

export type RoutePropsOf<Name extends string> =
	RawRouteEntry<Name> extends { props: infer P }
		? P
		: RawRouteEntry<Name> extends { props?: infer P }
			? [Exclude<P, undefined>] extends [never]
				? Record<never, never>
				: Exclude<P, undefined>
			: Record<string, any>;

export type RouteResultOf<Name extends string> =
	RawRouteEntry<Name> extends { result: infer R }
		? R
		: RawRouteEntry<Name> extends { result?: infer R }
			? unknown extends R
				? unknown
				: [Exclude<R, undefined>] extends [never]
					? unknown
					: Exclude<R, undefined>
			: unknown;

export type ResultMap = Record<string, any> & { [Symbol.iterator]?: never };

type IsAny<T> = 0 extends 1 & T ? true : false;

export type SetResultData<Name extends string> =
	IsAny<Name> extends true
		? any
		: unknown extends RouteResultOf<Name>
			? ResultMap
			: Extract<RouteResultOf<Name>, ResultMap>;

type RequiredKeysOf<T> = {
	[K in keyof T]-?: {} extends Pick<T, K> ? never : K;
}[keyof T];

export type IsPropsRequired<P> = [RequiredKeysOf<P>] extends [never] ? false : true;

export type ScreenPropsArgs<Name extends string> = HasTypedRoutes extends true
	? IsPropsRequired<RoutePropsOf<Name>> extends true
		? [props: RoutePropsOf<Name>, options?: NavigationItem]
		: [props?: RoutePropsOf<Name>, options?: NavigationItem]
	: [props?: Record<string, any>, options?: NavigationItem];

export type Screen<Name extends RouteName = RouteName> = HasTypedRoutes extends true
	? Name extends RouteName
		? IsPropsRequired<RoutePropsOf<Name>> extends true
			? {
					screen: {
						moduleName: Name;
						props: RoutePropsOf<Name>;
						options?: NavigationItem;
					};
				}
			: {
					screen: {
						moduleName: Name;
						props?: RoutePropsOf<Name>;
						options?: NavigationItem;
					};
				}
		: never
	: {
			screen: {
				moduleName: Name;
				props?: Record<string, any>;
				options?: NavigationItem;
			};
		};

export interface Stack {
	stack: {
		children: Array<Layout>;
		options?: {};
	};
}

export interface Tabs {
	tabs: {
		children: Array<Layout>;
		options?: {
			selectedIndex?: number;
		};
	};
}

export interface Drawer {
	drawer: {
		children: [Layout, Layout];
		options?: {
			maxDrawerWidth?: number;
			minDrawerMargin?: number;
			menuInteractive?: boolean;
		};
	};
}

export type HasCustomLayouts = keyof CustomLayoutMap extends never ? false : true;

export type CustomLayout = HasCustomLayouts extends true
	? {
			[K in Extract<keyof CustomLayoutMap, string>]: Record<K, CustomLayoutMap[K]>;
		}[Extract<keyof CustomLayoutMap, string>]
	: never;

export type BuiltInLayout = Screen | Stack | Tabs | Drawer;
export type Layout = BuiltInLayout | CustomLayout;

export type RouteMode = 'modal' | 'present' | 'push';
export type LayoutMode = 'modal' | 'present' | 'normal';

export interface Route {
	sceneId: string;
	moduleName: string;
	mode: LayoutMode;
	presentingId: string | null;
}

export interface NavigationSnapshot {
	rootGeneration: number;
	currentRoute: Route | null;
	layers: RouteGraph[];
}

export interface RouteGraph {
	layout: string;
	sceneId: string;
	mode: LayoutMode;
	children?: RouteGraph[];
}

export interface RouteConfig {
	path?: string;
	dependency?: RouteName;
	mode?: RouteMode;
	options?: NavigationItem;
}

export interface RouteData {
	moduleName: string;
	path?: string;
	dependency?: string;
	mode: RouteMode;
}

export interface RouteInfo {
	moduleName: string;
	mode: RouteMode;
	dependencies: string[];
	props: object;
	options: NavigationItem;
}

export interface RouteProcessContext {
	rootGeneration: number;
	isSuperseded: () => boolean;
}

export type RouteHandleResult = [boolean, RouteGraph | null, DispatchResult?];

export interface RouteHandler {
	/**
	 * @param graph - current RouteGraph to process
	 * @param target - route may add to the graph
	 * @param context - active navigation session context
	 * @returns [boolean, RouteGraph | null, DispatchResult?] - if the route is handled, return true and childGraph for next Handler to process, [false, graph] otherwise
	 */
	process: (
		graph: RouteGraph,
		target: RouteInfo,
		context?: RouteProcessContext,
	) => Promise<RouteHandleResult>;
}

export type RouteInterceptor = (path: string) => boolean | Promise<boolean>;
