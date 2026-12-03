import { TurboModuleRegistry } from 'react-native';
import type { CodegenTypes, TurboModule } from 'react-native';

export type LayoutMode = 'modal' | 'present' | 'normal';

export interface DispatchResultWire {
	ok: boolean;
	code: string;
	message?: string;
	sceneId?: string;
}

export interface Route {
	sceneId: string;
	moduleName: string;
	mode: LayoutMode;
	presentingId: string | null;
	requestCode: number;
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

export interface Spec extends TurboModule {
	getConstants: () => {
		RESULT_OK: number;
		RESULT_CANCEL: number;
		RESULT_BLOCK: number;
	};

	startRegisterReactComponent: () => void;
	endRegisterReactComponent: () => void;
	registerReactComponent: (appKey: string, options: CodegenTypes.UnsafeObject) => void;
	signalFirstRenderComplete: (sceneId: string) => void;
	setRoot: (layout: CodegenTypes.UnsafeObject, sticky: boolean) => Promise<DispatchResultWire>;
	setResult: (
		sceneId: string,
		resultCode: number,
		data?: CodegenTypes.UnsafeObject | null,
	) => void;
	dispatch: (
		sceneId: string,
		action: string,
		params: CodegenTypes.UnsafeObject,
	) => Promise<DispatchResultWire>;
	currentTab: (sceneId: string) => Promise<number>;
	isStackRoot: (sceneId: string) => Promise<boolean>;
	findSceneIdByModuleName: (moduleName: string) => Promise<string | null>;
	currentRoute: () => Promise<Route | null>;
	/** @deprecated Use navigationSnapshot() and read its layers. */
	routeGraph: () => Promise<RouteGraph[]>;
	navigationSnapshot: () => Promise<NavigationSnapshot>;

	setBeforeRemoveEnabled: (sceneId: string, enabled: boolean) => void;
	setDefaultOptions: (options: CodegenTypes.UnsafeObject) => void;
	updateOptions: (sceneId: string, options: CodegenTypes.UnsafeObject) => void;
	updateTabBar: (sceneId: string, item: CodegenTypes.UnsafeObject) => void;
	setTabItem: (sceneId: string, items: Array<CodegenTypes.UnsafeObject>) => void;
}

export default TurboModuleRegistry.getEnforcing<Spec>('HBDNativeNavigation');
