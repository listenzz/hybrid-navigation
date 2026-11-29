import type { SceneLifecycleState, Visibility } from '../Route';
import NativeEvent from '../NativeEvent';

export type SceneLifecycleListener = (
	state: SceneLifecycleState,
	prevState: SceneLifecycleState,
) => void;
export type GlobalSceneLifecycleListener = (
	sceneId: string,
	state: SceneLifecycleState,
	prevState: SceneLifecycleState,
) => void;
export type VisibilityEventListener = (visibility: Visibility) => void;
export type GlobalVisibilityEventListener = (sceneId: string, visibility: Visibility) => void;

const VALID_STATES = new Set<SceneLifecycleState>([
	'created',
	'visible',
	'invisible',
	'destroyed',
]);

function normalizeLifecycleState(raw: string): SceneLifecycleState {
	if (VALID_STATES.has(raw as SceneLifecycleState)) {
		return raw as SceneLifecycleState;
	}
	return 'created';
}

const MAX_DESTROYED_SCENES = 2000;

export default class LifecycleEventHandler {
	private sceneStates = new Map<string, SceneLifecycleState>();
	private destroyedScenes = new Set<string>();
	private lifecycleListeners: Record<string, SceneLifecycleListener[]> = {};
	private globalLifecycleListeners: GlobalSceneLifecycleListener[] = [];
	private visibilityListeners: Record<string, VisibilityEventListener[]> = {};
	private globalVisibilityListeners: GlobalVisibilityEventListener[] = [];

	handleSceneLifecycle(onSceneDestroyed?: (sceneId: string) => void) {
		NativeEvent.onSceneStateChange(({ sceneId, state, prevState }) => {
			const next = normalizeLifecycleState(state);
			const prev = normalizeLifecycleState(prevState);

			if (next !== 'destroyed') {
				this.destroyedScenes.delete(sceneId);
			}
			this.sceneStates.set(sceneId, next);

			const visibilityChange: Visibility | null =
				next === 'visible'
					? 'visible'
					: prev === 'visible' && (next === 'invisible' || next === 'destroyed')
						? 'invisible'
						: null;

			if (visibilityChange) {
				this.globalVisibilityListeners
					.slice()
					.forEach(listener => listener(sceneId, visibilityChange));
			}

			this.globalLifecycleListeners
				.slice()
				.forEach(listener => listener(sceneId, next, prev));

			const sceneListeners = this.lifecycleListeners[sceneId];
			if (sceneListeners) {
				sceneListeners.slice().forEach(listener => listener(next, prev));
			}

			if (visibilityChange) {
				const visListeners = this.visibilityListeners[sceneId];
				if (visListeners) {
					visListeners.slice().forEach(listener => listener(visibilityChange));
				}
			}

			if (next === 'destroyed') {
				this.markSceneDestroyed(sceneId);
				onSceneDestroyed?.(sceneId);
				this.cleanupScene(sceneId);
			}
		});
	}

	private markSceneDestroyed(sceneId: string) {
		this.destroyedScenes.delete(sceneId);
		this.destroyedScenes.add(sceneId);
		if (this.destroyedScenes.size > MAX_DESTROYED_SCENES) {
			const oldest = this.destroyedScenes.values().next().value;
			if (oldest !== undefined) {
				this.destroyedScenes.delete(oldest);
			}
		}
	}

	getSceneState(sceneId: string): SceneLifecycleState {
		const activeState = this.sceneStates.get(sceneId);
		if (activeState !== undefined) {
			return activeState;
		}
		if (this.destroyedScenes.has(sceneId)) {
			return 'destroyed';
		}
		return 'created';
	}

	cleanupScene(sceneId: string) {
		this.sceneStates.delete(sceneId);
		delete this.lifecycleListeners[sceneId];
		delete this.visibilityListeners[sceneId];
	}

	addLifecycleListener(sceneId: string, listener: SceneLifecycleListener) {
		if (!this.lifecycleListeners[sceneId]) {
			this.lifecycleListeners[sceneId] = [];
		}
		this.lifecycleListeners[sceneId].push(listener);
	}

	removeLifecycleListener(sceneId: string, listener: SceneLifecycleListener) {
		const list = this.lifecycleListeners[sceneId];
		if (!list) {
			return;
		}
		const next = list.filter(l => l !== listener);
		if (next.length > 0) {
			this.lifecycleListeners[sceneId] = next;
		} else {
			delete this.lifecycleListeners[sceneId];
		}
	}

	addGlobalLifecycleListener(listener: GlobalSceneLifecycleListener) {
		this.globalLifecycleListeners.push(listener);
	}

	removeGlobalLifecycleListener(listener: GlobalSceneLifecycleListener) {
		this.globalLifecycleListeners = this.globalLifecycleListeners.filter(l => l !== listener);
	}

	addGlobalVisibilityEventListener(listener: GlobalVisibilityEventListener) {
		this.globalVisibilityListeners.push(listener);
	}

	removeGlobalVisibilityEventListener(listener: GlobalVisibilityEventListener) {
		this.globalVisibilityListeners = this.globalVisibilityListeners.filter(l => l !== listener);
	}

	addVisibilityEventListener(sceneId: string, listener: VisibilityEventListener) {
		if (!this.visibilityListeners[sceneId]) {
			this.visibilityListeners[sceneId] = [];
		}
		this.visibilityListeners[sceneId].push(listener);
	}

	removeVisibilityEventListener(sceneId: string, listener: VisibilityEventListener) {
		const list = this.visibilityListeners[sceneId];
		if (!list) {
			return;
		}
		const next = list.filter(l => l !== listener);
		if (next.length > 0) {
			this.visibilityListeners[sceneId] = next;
		} else {
			delete this.visibilityListeners[sceneId];
		}
	}
}

export const lifecycleHandler = new LifecycleEventHandler();
