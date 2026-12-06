import { createContext } from 'react';

import store from './store';
import NativeNavigation from './NativeNavigation';
import { dispatchHandler } from './handler/DispatchCommandHandler';
import { leaveGuardHandler } from './handler/LeaveGuardHandler';
import {
	lifecycleHandler,
	type SceneLifecycleListener,
} from './handler/LifecycleEventHandler';
import { resultHandler } from './handler/ResultEventHandler';
import { isSceneCoveredInLayers } from './routeGraph';
import type { NavigationSubscription } from './Navigation';
import type { NavigationOption, TabBarStyle, TabItemInfo } from './Options';
import type {
	BeforeRemoveListener,
	BeforeRemoveOptions,
	CloseSelfOptions,
	DispatchResult,
	NavigationResult,
	RouteName,
	RouteResultOf,
	SceneLifecycleState,
	ScreenPropsArgs,
	SetResultData,
} from './Route';

export const NavigationContext = createContext<Navigator<any> | null>(null);

let tagGenerator = 0;

export class Navigator<CurrentRoute extends RouteName = RouteName> {
	static of<Name extends RouteName = RouteName>(sceneId: string): Navigator<Name> {
		let navigator = store.getNavigator(sceneId);
		if (!navigator) {
			navigator = new Navigator(sceneId);
			if (lifecycleHandler.getSceneState(sceneId) !== 'destroyed') {
				store.addNavigator(sceneId, navigator);
			}
		}
		return navigator as unknown as Navigator<Name>;
	}

	static async find<Name extends RouteName = RouteName>(
		moduleName: Name,
	): Promise<Navigator<Name> | undefined> {
		const sceneId = await NativeNavigation.findSceneIdByModuleName(moduleName);
		if (sceneId) {
			const navigator = Navigator.of<Name>(sceneId);
			if (!navigator.moduleName) {
				navigator.moduleName = moduleName;
			}
			return navigator;
		}
	}

	static async current(): Promise<Navigator | undefined> {
		const route = await NativeNavigation.currentRoute();
		if (!route) {
			return undefined;
		}
		const navigator = Navigator.of(route.sceneId);
		if (!navigator.moduleName && route.moduleName) {
			navigator.moduleName = route.moduleName;
		}
		return navigator;
	}

	constructor(public sceneId: string, public moduleName?: string) {}

	get lifecycleState(): SceneLifecycleState {
		return lifecycleHandler.getSceneState(this.sceneId);
	}

	private dispatchForResult = async <T = unknown>(
		action: string,
		params: Record<string, any>,
		warnOnFailure?: (code: DispatchResult['code']) => string,
	): Promise<NavigationResult<T>> => {
		const requestCode = --tagGenerator;
		const { promise, cancel } = resultHandler.prepareResult<T>(this.sceneId, requestCode);
		let result: DispatchResult;
		try {
			result = await dispatchHandler.dispatch(this.sceneId, action, {
				...params,
				requestCode,
			});
		} catch (error) {
			cancel();
			throw error;
		}
		if (!result.ok) {
			cancel();
			if (warnOnFailure) {
				console.warn(warnOnFailure(result.code));
			}
			return { status: 'blocked', reason: result.code };
		}
		return promise;
	};

	push = async <Name extends RouteName = RouteName, T = RouteResultOf<Name>>(
		moduleName: Name,
		...args: ScreenPropsArgs<Name>
	): Promise<NavigationResult<T>> => {
		const [props = {}, options = {}] = args;
		return this.dispatchForResult<T>('push', {
			moduleName,
			from: this.moduleName,
			to: moduleName,
			props: props as object,
			options,
		});
	};

	pop = (): Promise<DispatchResult> =>
		dispatchHandler.dispatch(this.sceneId, 'pop', { from: this.moduleName });

	popTo = (
		moduleName: RouteName | (string & {}),
		inclusive: boolean = false,
	): Promise<DispatchResult> =>
		dispatchHandler.dispatch(this.sceneId, 'popTo', {
			moduleName,
			inclusive,
			from: this.moduleName,
			to: moduleName,
		});

	popToRoot = (): Promise<DispatchResult> =>
		dispatchHandler.dispatch(this.sceneId, 'popToRoot', { from: this.moduleName });

	redirectTo = <Name extends RouteName = RouteName>(
		moduleName: Name,
		...args: ScreenPropsArgs<Name>
	): Promise<DispatchResult> => {
		const [props = {}, options = {}] = args;
		return dispatchHandler.dispatch(this.sceneId, 'redirectTo', {
			moduleName,
			from: this.moduleName,
			to: moduleName,
			props: props as object,
			options,
		});
	};

	present = async <Name extends RouteName = RouteName, T = RouteResultOf<Name>>(
		moduleName: Name,
		...args: ScreenPropsArgs<Name>
	): Promise<NavigationResult<T>> => {
		const [props = {}, options = {}] = args;
		return this.dispatchForResult<T>(
			'present',
			{
				moduleName,
				from: this.moduleName,
				to: moduleName,
				props: props as object,
				options,
			},
			code => `present from:${this.moduleName} to:${moduleName} failed (${code}).`,
		);
	};

	dismiss = (): Promise<DispatchResult> =>
		dispatchHandler.dispatch(this.sceneId, 'dismiss', { from: this.moduleName });

	closeSelf = (options?: CloseSelfOptions<SetResultData<CurrentRoute>>): Promise<DispatchResult> =>
		dispatchHandler.dispatch(this.sceneId, 'close', {
			from: this.moduleName,
			...(options?.bypassBeforeRemove && { bypassBeforeRemove: true }),
			...(options?.result && { result: resultHandler.normalizePendingResult(options.result) }),
		});

	showModal = async <Name extends RouteName = RouteName, T = RouteResultOf<Name>>(
		moduleName: Name,
		...args: ScreenPropsArgs<Name>
	): Promise<NavigationResult<T>> => {
		const [props = {}, options = {}] = args;
		return this.dispatchForResult<T>(
			'showModal',
			{
				moduleName,
				from: this.moduleName,
				to: moduleName,
				props: props as object,
				options,
			},
			code => `showModal from:${this.moduleName} to:${moduleName} failed (${code}).`,
		);
	};

	setResult = (
		resultCode: number,
		data: SetResultData<CurrentRoute> | null = null,
	): void => resultHandler.setResult(this.sceneId, resultCode, data);

	switchTab = (
		target: number | string,
		popToRoot: boolean = false,
	): Promise<DispatchResult> =>
		dispatchHandler.dispatch(this.sceneId, 'switchTab', {
			from: this.moduleName,
			to: target,
			popToRoot,
		});

	toggleMenu = (): Promise<DispatchResult> =>
		dispatchHandler.dispatch(this.sceneId, 'toggleMenu', {
			from: this.moduleName,
		});

	openMenu = (): Promise<DispatchResult> =>
		dispatchHandler.dispatch(this.sceneId, 'openMenu', { from: this.moduleName });

	closeMenu = (): Promise<DispatchResult> =>
		dispatchHandler.dispatch(this.sceneId, 'closeMenu', { from: this.moduleName });

	setMenuInteractive = (enabled: boolean): Promise<DispatchResult> =>
		dispatchHandler.dispatch(this.sceneId, 'setMenuInteractive', {
			enabled,
			from: this.moduleName,
		});

	updateOptions = (options: NavigationOption): void =>
		NativeNavigation.updateOptions(this.sceneId, options);

	updateTabBar = (options: TabBarStyle): void =>
		NativeNavigation.updateTabBar(this.sceneId, options);

	setTabItem = (item: TabItemInfo | TabItemInfo[]): void => {
		const items = Array.isArray(item) ? item : [item];
		NativeNavigation.setTabItem(this.sceneId, items);
	};

	isStackRoot = (): Promise<boolean> => NativeNavigation.isStackRoot(this.sceneId);

	currentTab = (): Promise<number> => NativeNavigation.currentTab(this.sceneId);

	isCovered = async (): Promise<boolean> => {
		try {
			const { layers } = await NativeNavigation.navigationSnapshot();
			return isSceneCoveredInLayers(layers, this.sceneId);
		} catch {
			return false;
		}
	};

	addLifecycleListener = (listener: SceneLifecycleListener): NavigationSubscription => {
		const remove = lifecycleHandler.addLifecycleListener(this.sceneId, listener);
		return { remove };
	};

	addBeforeRemoveListener = (
		listener: BeforeRemoveListener,
		options?: BeforeRemoveOptions,
	): NavigationSubscription => {
		const remove = leaveGuardHandler.addListener(this.sceneId, listener, options);
		return { remove };
	};
}
