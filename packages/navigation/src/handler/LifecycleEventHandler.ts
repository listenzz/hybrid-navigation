import type { SceneLifecycleState } from '../Route';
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
	private lifecycleListeners = new Map<string, Array<{ fn: SceneLifecycleListener }>>();
	private globalLifecycleListeners: Array<{ fn: GlobalSceneLifecycleListener }> = [];
	private visibleHoldCounts = new Map<string, number>();
	private deferredVisible = new Set<string>();

	handleSceneLifecycle(onSceneDestroyed?: (sceneId: string) => void) {
		NativeEvent.onSceneStateChange(({ sceneId, state, prevState }) => {
			const next = normalizeLifecycleState(state);
			const prev = normalizeLifecycleState(prevState);

			if (
				next === 'visible' &&
				(this.visibleHoldCounts.get(sceneId) ?? 0) > 0 &&
				this.sceneStates.get(sceneId) === 'invisible'
			) {
				this.deferredVisible.add(sceneId);
				return;
			}

			if (next === 'invisible' && this.deferredVisible.delete(sceneId)) {
				if (this.sceneStates.get(sceneId) === 'invisible') {
					return;
				}
			}

			let effectivePrev = prev;
			if (next === 'destroyed') {
				if (this.deferredVisible.delete(sceneId)) {
					effectivePrev = this.sceneStates.get(sceneId) ?? prev;
				}
				this.visibleHoldCounts.delete(sceneId);
			} else {
				this.deferredVisible.delete(sceneId);
			}

			this.deliverSceneStateChange(sceneId, next, effectivePrev, onSceneDestroyed);
		});
	}

	private deliverSceneStateChange(
		sceneId: string,
		next: SceneLifecycleState,
		prev: SceneLifecycleState,
		onSceneDestroyed?: (sceneId: string) => void,
	) {
		if (next !== 'destroyed') {
			this.destroyedScenes.delete(sceneId);
		}
		this.sceneStates.set(sceneId, next);

		try {
			for (const { fn } of this.globalLifecycleListeners.slice()) {
				try {
					fn(sceneId, next, prev);
				} catch (error) {
					console.error('[hybrid-navigation] Global lifecycle listener threw an error.', error);
				}
			}

			const sceneListeners = this.lifecycleListeners.get(sceneId);
			if (sceneListeners) {
				for (const { fn } of sceneListeners.slice()) {
					try {
						fn(next, prev);
					} catch (error) {
						console.error('[hybrid-navigation] Scene lifecycle listener threw an error.', error);
					}
				}
			}
		} finally {
			if (next === 'destroyed') {
				this.markSceneDestroyed(sceneId);
				try {
					onSceneDestroyed?.(sceneId);
				} catch (error) {
					console.error('[hybrid-navigation] Scene destroy cleanup threw an error.', error);
				} finally {
					this.cleanupScene(sceneId);
				}
			}
		}
	}

	holdVisible(sceneIds: Iterable<string>): () => void {
		const targets = Array.from(new Set(sceneIds));
		for (const sceneId of targets) {
			this.visibleHoldCounts.set(sceneId, (this.visibleHoldCounts.get(sceneId) ?? 0) + 1);
		}
		let released = false;
		return () => {
			if (released) {
				return;
			}
			released = true;
			for (const sceneId of targets) {
				const count = this.visibleHoldCounts.get(sceneId) ?? 0;
				if (count > 1) {
					this.visibleHoldCounts.set(sceneId, count - 1);
					continue;
				}
				this.visibleHoldCounts.delete(sceneId);
				if (
					this.deferredVisible.delete(sceneId) &&
					this.sceneStates.get(sceneId) === 'invisible'
				) {
					this.deliverSceneStateChange(sceneId, 'visible', 'invisible');
				}
			}
		};
	}

	clearVisibleHolds() {
		this.visibleHoldCounts.clear();
		this.deferredVisible.clear();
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
		this.lifecycleListeners.delete(sceneId);
		this.visibleHoldCounts.delete(sceneId);
		this.deferredVisible.delete(sceneId);
	}

	addLifecycleListener(sceneId: string, listener: SceneLifecycleListener): () => void {
		let list = this.lifecycleListeners.get(sceneId);
		if (!list) {
			list = [];
			this.lifecycleListeners.set(sceneId, list);
		}
		const entry = { fn: listener };
		list.push(entry);
		return () => {
			const current = this.lifecycleListeners.get(sceneId);
			if (!current) {
				return;
			}
			const index = current.indexOf(entry);
			if (index >= 0) {
				current.splice(index, 1);
			}
			if (current.length === 0) {
				this.lifecycleListeners.delete(sceneId);
			}
		};
	}

	addGlobalLifecycleListener(listener: GlobalSceneLifecycleListener): () => void {
		const entry = { fn: listener };
		this.globalLifecycleListeners.push(entry);
		return () => {
			const index = this.globalLifecycleListeners.indexOf(entry);
			if (index >= 0) {
				this.globalLifecycleListeners.splice(index, 1);
			}
		};
	}
}

export const lifecycleHandler = new LifecycleEventHandler();
