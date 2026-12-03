import { TurboModuleRegistry } from 'react-native';
import type { CodegenTypes, TurboModule } from 'react-native';

export type SceneStateChangeEvent = {
	sceneId: string;
	state: string;
	prevState: string;
};

export type ResultEvent = {
	sceneId: string;
	requestCode: number;
	resultCode: number;
	resultData: {};
};

export type BeforeRemoveRequestEvent = {
	sceneId: string;
	action: string;
};

export interface Spec extends TurboModule {
	readonly onBeforeRemoveRequest: CodegenTypes.EventEmitter<BeforeRemoveRequestEvent>;
	readonly onResult: CodegenTypes.EventEmitter<ResultEvent>;
	readonly willSetRoot: CodegenTypes.EventEmitter<void>;
	readonly didSetRoot: CodegenTypes.EventEmitter<void>;
	readonly onSceneStateChange: CodegenTypes.EventEmitter<SceneStateChangeEvent>;
}

export default TurboModuleRegistry.getEnforcing<Spec>('HBDNativeEvent');
