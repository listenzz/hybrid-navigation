import type React from 'react';
import { AppRegistry, ComponentProvider } from 'react-native';

import type { DefaultOptions } from './Options';
import type {
	DispatchResult,
	Layout,
	NavigationSnapshot,
	Route,
	RouteConfig,
	RouteName,
	SetRootOptions,
} from './Route';

import { layoutHandler, RootLayoutListener } from './handler/LayoutCommandHandler';
import { dispatchHandler } from './handler/DispatchCommandHandler';
import { RESULT_CANCEL, RESULT_OK, resultHandler } from './handler/ResultEventHandler';
import {
	GlobalSceneLifecycleListener,
	lifecycleHandler,
} from './handler/LifecycleEventHandler';

import { leaveGuardHandler } from './handler/LeaveGuardHandler';
import {
	cleanupSceneExitHandler,
	clearExitHandlers,
	setExitHandlerPresenceListener,
} from './handler/SceneExitHandler';
import NativeNavigation from './NativeNavigation';
import store from './store';
import { withNavigation } from './NavigationComponentWrap';
import {
	bumpRouteConfigVersion,
	clearRouteConfigs,
	setRouteConfig,
} from './routeConfigRegistry';

import type { DispatchParams, NavigationInterceptor } from './handler/DispatchCommandHandler';
export type {
	DispatchParams,
	InterceptParams,
	NavigationInterceptor,
} from './handler/DispatchCommandHandler';
export type {
	GlobalSceneLifecycleListener,
	SceneLifecycleListener,
} from './handler/LifecycleEventHandler';
export type { RootLayoutListener } from './handler/LayoutCommandHandler';

export { RESULT_CANCEL, RESULT_OK };

export type NavigationSubscription = {
	remove: () => void;
};

export type HOC = (WrappedComponent: React.ComponentType<any>) => React.ComponentType<any>;

export interface Navigation {
	startRegisterComponent(hoc?: HOC): void;
	endRegisterComponent(): void;
	registerComponent<Name extends RouteName = RouteName>(
		appKey: Name,
		getComponentFunc: ComponentProvider,
		routeConfig?: RouteConfig,
	): void;

	setDefaultOptions(options: DefaultOptions): void;
	setRoot(layout: Layout, options?: SetRootOptions): Promise<DispatchResult>;
	addRootLayoutUpdateListener(
		willSetRoot?: RootLayoutListener,
		didSetRoot?: RootLayoutListener,
	): NavigationSubscription;

	dispatch(sceneId: string, action: string, params?: DispatchParams): Promise<DispatchResult>;
	addInterceptor(interceptor: NavigationInterceptor): NavigationSubscription;

	currentRoute(): Promise<Route | null>;
	navigationSnapshot(): Promise<NavigationSnapshot>;
	addGlobalLifecycleListener(listener: GlobalSceneLifecycleListener): NavigationSubscription;
}

class NavigationImpl implements Navigation {
	constructor() {
		setExitHandlerPresenceListener((sceneId, active) => {
			leaveGuardHandler.setExitHandlerActive(sceneId, active);
		});
		leaveGuardHandler.handleNativeBeforeRemoveRequests(sceneId =>
			dispatchHandler.dispatch(
				sceneId,
				'close',
				{ from: store.getNavigator(sceneId)?.moduleName },
				{ source: 'back' },
			),
		);
		layoutHandler.handleRootLayoutChange(() => {
			leaveGuardHandler.onRootReset();
			lifecycleHandler.clearVisibleHolds();
			resultHandler.invalidateAll('root_reset');
			clearExitHandlers();
			store.clearNavigators();
		});
		lifecycleHandler.handleSceneLifecycle(sceneId => {
			leaveGuardHandler.onSceneDestroyed(sceneId);
			resultHandler.invalidateResultEventListener(sceneId, 'unmounted');
			cleanupSceneExitHandler(sceneId);
			store.removeNavigator(sceneId);
		});
		resultHandler.handleComponentResult();
	}

	private hoc?: HOC;
	private registerEnded = false;

	startRegisterComponent(hoc?: HOC) {
		this.hoc = hoc;
		this.registerEnded = false;
		clearRouteConfigs();
		NativeNavigation.startRegisterReactComponent();
	}

	endRegisterComponent() {
		if (this.registerEnded) {
			console.warn("Please don't call ReactRegistry#endRegisterComponent multiple times.");
			return;
		}
		this.registerEnded = true;
		bumpRouteConfigVersion();
		NativeNavigation.endRegisterReactComponent();
	}

	registerComponent<Name extends RouteName = RouteName>(
		appKey: Name,
		getComponentFunc: ComponentProvider,
		routeConfig?: RouteConfig,
	) {
		if (routeConfig && (routeConfig.path || routeConfig.dependency || routeConfig.mode)) {
			setRouteConfig(appKey, routeConfig);
		}

		const hoc = this.hoc;
		NativeNavigation.registerReactComponent(appKey, routeConfig?.options ?? {});
		let CachedRootComponent: React.ComponentType<any> | undefined;
		AppRegistry.registerComponent(appKey, () => {
			if (!CachedRootComponent) {
				let WrappedComponent = getComponentFunc();
				if (hoc) {
					WrappedComponent = hoc(WrappedComponent);
				}
				CachedRootComponent = withNavigation(appKey)(WrappedComponent);
			}
			return CachedRootComponent;
		});
	}

	setDefaultOptions(options: DefaultOptions) {
		NativeNavigation.setDefaultOptions(options);
	}

	setRoot(layout: Layout, options?: SetRootOptions) {
		return layoutHandler.setRoot(layout, options);
	}

	addRootLayoutUpdateListener(
		willSetRoot?: RootLayoutListener,
		didSetRoot?: RootLayoutListener,
	): NavigationSubscription {
		const remove = layoutHandler.addRootLayoutUpdateListener(willSetRoot, didSetRoot);
		return { remove };
	}

	dispatch(sceneId: string, action: string, params: DispatchParams = {}) {
		return dispatchHandler.dispatch(sceneId, action, params, { source: 'external' });
	}

	addInterceptor(interceptor: NavigationInterceptor): NavigationSubscription {
		const remove = dispatchHandler.addInterceptor(interceptor);
		return { remove };
	}

	currentRoute(): Promise<Route | null> {
		return NativeNavigation.currentRoute();
	}

	navigationSnapshot(): Promise<NavigationSnapshot> {
		return NativeNavigation.navigationSnapshot();
	}

	addGlobalLifecycleListener(listener: GlobalSceneLifecycleListener): NavigationSubscription {
		const remove = lifecycleHandler.addGlobalLifecycleListener(listener);
		return { remove };
	}
}

export default new NavigationImpl() as Navigation;
