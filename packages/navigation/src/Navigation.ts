import type React from 'react';
import { AppRegistry, ComponentProvider } from 'react-native';

import type { DefaultOptions, NavigationOption, TabBarStyle, TabItemInfo } from './Options';
import type {
	BeforeRemoveListener,
	BeforeRemoveOptions,
	BuildInLayout,
	DispatchResult,
	Layout,
	NavigationResult,
	NavigationSnapshot,
	ResultMap,
	Route,
	RouteConfig,
	RouteGraph,
	RouteName,
	SceneLifecycleState,
	SetRootOptions,
} from './Route';

import { layoutHandler, RootLayoutListener } from './handler/LayoutCommandHandler';
import { dispatchHandler } from './handler/DispatchCommandHandler';
import {
	RESULT_BLOCK,
	RESULT_CANCEL,
	RESULT_OK,
	resultHandler,
} from './handler/ResultEventHandler';
import {
	GlobalSceneLifecycleListener,
	GlobalVisibilityEventListener,
	lifecycleHandler,
	SceneLifecycleListener,
	VisibilityEventListener,
} from './handler/LifecycleEventHandler';

import { leaveGuardHandler, BEFORE_REMOVE_SOURCE_PROP } from './handler/LeaveGuardHandler';
import NativeNavigation from './NativeNavigation';
import { isSceneCoveredInLayers } from './sceneCoverage';
import store from './store';
import { withNavigation } from './NavigationComponentWrap';
import {
	bumpRouteConfigVersion,
	clearRouteConfigs,
	setRouteConfig,
} from './routeConfigRegistry';

export type { ResultType } from './handler/ResultEventHandler';
import type { DispatchParams, NavigationInterceptor } from './handler/DispatchCommandHandler';
export type {
	DispatchParams,
	InterceptParams,
	NavigationInterceptor,
} from './handler/DispatchCommandHandler';
export type {
	GlobalSceneLifecycleListener,
	GlobalVisibilityEventListener,
	SceneLifecycleListener,
	VisibilityEventListener,
} from './handler/LifecycleEventHandler';
export type { RootLayoutListener } from './handler/LayoutCommandHandler';

export { RESULT_CANCEL, RESULT_OK, RESULT_BLOCK };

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

	addLifecycleListener(sceneId: string, listener: SceneLifecycleListener): NavigationSubscription;
	addGlobalLifecycleListener(listener: GlobalSceneLifecycleListener): NavigationSubscription;
	getSceneState(sceneId: string): SceneLifecycleState;
	addGlobalVisibilityEventListener(
		listener: GlobalVisibilityEventListener,
	): NavigationSubscription;
	addVisibilityEventListener(
		sceneId: string,
		listener: VisibilityEventListener,
	): NavigationSubscription;

	dispatch(sceneId: string, action: string, params?: DispatchParams): Promise<DispatchResult>;
	addInterceptor(interceptor: NavigationInterceptor): NavigationSubscription;
	setResult<T extends ResultMap = ResultMap>(
		sceneId: string,
		resultCode: number,
		data?: T | null,
	): void;
	result<T = unknown>(sceneId: string, requestCode: number): Promise<NavigationResult<T>>;
	setRoot(layout: BuildInLayout | Layout, options?: SetRootOptions): Promise<DispatchResult>;
	addRootLayoutUpdateListener(
		willSetRoot?: RootLayoutListener,
		didSetRoot?: RootLayoutListener,
	): NavigationSubscription;

	currentTab(sceneId: string): Promise<number>;
	findSceneIdByModuleName(moduleName: RouteName): Promise<string | null>;
	isStackRoot(sceneId: string): Promise<boolean>;
	currentRoute(): Promise<Route | null>;
	navigationSnapshot(): Promise<NavigationSnapshot>;
	addBeforeRemoveListener(
		sceneId: string,
		listener: BeforeRemoveListener,
		options?: BeforeRemoveOptions,
	): NavigationSubscription;
	isSceneCovered(sceneId: string): Promise<boolean>;
	/** @deprecated Use (await navigationSnapshot()).layers instead. */
	routeGraph(): Promise<RouteGraph[]>;

	setDefaultOptions(options: DefaultOptions): void;
	updateOptions(sceneId: string, options: NavigationOption): void;
	updateTabBar(sceneId: string, options: TabBarStyle): void;
	setTabItem(sceneId: string, item: TabItemInfo | TabItemInfo[]): void;
	setMenuInteractive(sceneId: string, enabled: boolean): Promise<DispatchResult>;
}

class NavigationImpl implements Navigation {
	constructor() {
		leaveGuardHandler.setDispatcher((sceneId, action, params) => dispatchHandler.dispatch(sceneId, action, params));
		leaveGuardHandler.handleNativeBeforeRemoveRequests();
		layoutHandler.handleRootLayoutChange(() => {
			leaveGuardHandler.onRootReset();
			resultHandler.invalidateAll('root_reset');
		});
		lifecycleHandler.handleSceneLifecycle(sceneId => {
			leaveGuardHandler.onSceneDestroyed(sceneId);
			resultHandler.invalidateResultEventListener(sceneId, 'unmounted');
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

		if (routeConfig?.options !== undefined || routeConfig?.lazy === true) {
			NativeNavigation.registerReactComponent(appKey, routeConfig.options ?? {});
			let CachedRootComponent: React.ComponentType<any> | undefined;
			AppRegistry.registerComponent(appKey, () => {
				if (!CachedRootComponent) {
					let WrappedComponent = getComponentFunc();
					if (__DEV__ && (WrappedComponent as any)?.navigationItem) {
						console.warn(
							`[hybrid-navigation] "${appKey}" enabled lazy registration via registerComponent(), so withNavigationItem() on the component is ignored.`,
						);
					}
					if (hoc) {
						WrappedComponent = hoc(WrappedComponent);
					}
					CachedRootComponent = withNavigation(appKey)(WrappedComponent);
				}
				return CachedRootComponent;
			});
			return;
		}

		let WrappedComponent = getComponentFunc();
		if (hoc) {
			WrappedComponent = hoc(WrappedComponent);
		}

		const options: object = (WrappedComponent as any).navigationItem || {};
		NativeNavigation.registerReactComponent(appKey, options);

		const RootComponent = withNavigation(appKey)(WrappedComponent);
		AppRegistry.registerComponent(appKey, () => RootComponent);
	}

	addLifecycleListener(
		sceneId: string,
		listener: SceneLifecycleListener,
	): NavigationSubscription {
		lifecycleHandler.addLifecycleListener(sceneId, listener);
		return {
			remove: () => lifecycleHandler.removeLifecycleListener(sceneId, listener),
		};
	}

	addGlobalLifecycleListener(listener: GlobalSceneLifecycleListener): NavigationSubscription {
		lifecycleHandler.addGlobalLifecycleListener(listener);
		return {
			remove: () => lifecycleHandler.removeGlobalLifecycleListener(listener),
		};
	}

	getSceneState(sceneId: string): SceneLifecycleState {
		return lifecycleHandler.getSceneState(sceneId);
	}

	addGlobalVisibilityEventListener(
		listener: GlobalVisibilityEventListener,
	): NavigationSubscription {
		lifecycleHandler.addGlobalVisibilityEventListener(listener);
		return {
			remove: () => lifecycleHandler.removeGlobalVisibilityEventListener(listener),
		};
	}

	addVisibilityEventListener(
		sceneId: string,
		listener: VisibilityEventListener,
	): NavigationSubscription {
		lifecycleHandler.addVisibilityEventListener(sceneId, listener);
		return {
			remove: () => lifecycleHandler.removeVisibilityEventListener(sceneId, listener),
		};
	}

	dispatch(sceneId: string, action: string, params: DispatchParams = {}) {
		return dispatchHandler.dispatch(sceneId, action, { ...params, [BEFORE_REMOVE_SOURCE_PROP]: 'external' });
	}

	addInterceptor(interceptor: NavigationInterceptor): NavigationSubscription {
		dispatchHandler.addInterceptor(interceptor);
		return {
			remove: () => dispatchHandler.removeInterceptor(interceptor),
		};
	}

	setResult = <T extends ResultMap = ResultMap>(
		sceneId: string,
		resultCode: number,
		data: T | null = null,
	): void => {
		resultHandler.setResult(sceneId, resultCode, data);
	};

	result<T = unknown>(sceneId: string, requestCode: number) {
		return resultHandler.waitResult<T>(sceneId, requestCode);
	}

	setRoot(layout: BuildInLayout | Layout, options?: SetRootOptions) {
		return layoutHandler.setRoot(layout, options);
	}

	addRootLayoutUpdateListener(
		willSetRoot?: RootLayoutListener,
		didSetRoot?: RootLayoutListener,
	): NavigationSubscription {
		const remove = layoutHandler.addRootLayoutUpdateListener(willSetRoot, didSetRoot);
		return { remove };
	}

	currentTab(sceneId: string) {
		return NativeNavigation.currentTab(sceneId);
	}

	findSceneIdByModuleName(moduleName: RouteName) {
		return NativeNavigation.findSceneIdByModuleName(moduleName);
	}

	isStackRoot(sceneId: string) {
		return NativeNavigation.isStackRoot(sceneId);
	}

	currentRoute(): Promise<Route | null> {
		return NativeNavigation.currentRoute();
	}

	navigationSnapshot(): Promise<NavigationSnapshot> {
		return NativeNavigation.navigationSnapshot();
	}

	addBeforeRemoveListener(
		sceneId: string,
		listener: BeforeRemoveListener,
		options?: BeforeRemoveOptions,
	): NavigationSubscription {
		const remove = leaveGuardHandler.addListener(sceneId, listener, options);
		return { remove };
	}

	async isSceneCovered(sceneId: string): Promise<boolean> {
		try {
			const { layers } = await NativeNavigation.navigationSnapshot();
			return isSceneCoveredInLayers(layers, sceneId, 'visual');
		} catch {
			return false;
		}
	}

	async routeGraph(): Promise<RouteGraph[]> {
		return (await NativeNavigation.navigationSnapshot()).layers;
	}

	setDefaultOptions(options: DefaultOptions) {
		NativeNavigation.setDefaultOptions(options);
	}

	updateOptions(sceneId: string, options: NavigationOption) {
		NativeNavigation.updateOptions(sceneId, options);
	}

	updateTabBar(sceneId: string, options: TabBarStyle) {
		NativeNavigation.updateTabBar(sceneId, options);
	}

	setTabItem(sceneId: string, item: TabItemInfo | TabItemInfo[]) {
		const items = Array.isArray(item) ? item : [item];
		NativeNavigation.setTabItem(sceneId, items);
	}

	setMenuInteractive(sceneId: string, enabled: boolean) {
		return this.dispatch(sceneId, 'setMenuInteractive', { enabled });
	}
}

export default new NavigationImpl() as Navigation;
