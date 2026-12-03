import NativeEvent from '../NativeEvent';
import NativeNavigation from '../NativeNavigation';
import type {
	BeforeRemoveEvent,
	BeforeRemoveListener,
	BeforeRemoveOptions,
	BeforeRemoveSource,
	DispatchResult,
	LeaveAction,
	RouteGraph,
} from '../Route';
import { isScreenGraph, type ScreenGraph } from '../router/screen';
import type { DispatchParams } from './DispatchCommandHandler';
import { lifecycleHandler } from './LifecycleEventHandler';

function containsScene(graph: RouteGraph, sceneId: string): boolean {
	if (graph.sceneId === sceneId) {
		return true;
	}
	return Boolean(graph.children?.some(child => containsScene(child, sceneId)));
}

function findSceneInGraph(
	graph: RouteGraph,
	predicate: (node: ScreenGraph) => boolean,
): ScreenGraph | null {
	if (isScreenGraph(graph)) {
		return predicate(graph) ? graph : null;
	}
	if (!graph.children) {
		return null;
	}
	for (const child of graph.children) {
		const found = findSceneInGraph(child, predicate);
		if (found) {
			return found;
		}
	}
	return null;
}

export const BEFORE_REMOVE_SOURCE_PROP = '__hbdBeforeRemoveSource';

const GUARDED_ACTIONS = new Set<LeaveAction>([
	'pop',
	'popTo',
	'popToRoot',
	'dismiss',
	'hideModal',
	'close',
	'redirectTo',
]);

const BYPASS_PROP = '__hbdBypassBeforeRemove';
const APPROVED_SCENES_PROP = '__hbdApprovedBeforeRemoveScenes';

function isBeforeRemoveSource(value: unknown): value is BeforeRemoveSource {
	return value === 'back' || value === 'self' || value === 'external';
}

function collectScreenIds(graph: RouteGraph, out: string[]): void {
	if (graph.layout === 'screen') {
		out.push(graph.sceneId);
		return;
	}
	if (!graph.children) {
		return;
	}
	for (let i = graph.children.length - 1; i >= 0; i--) {
		collectScreenIds(graph.children[i], out);
	}
}

function findContainingStack(graph: RouteGraph, sceneId: string): RouteGraph | null {
	for (const child of graph.children ?? []) {
		if (!containsScene(child, sceneId)) continue;
		return findContainingStack(child, sceneId) ?? (graph.layout === 'stack' ? graph : null);
	}
	return null;
}

function collectRemovedStackScenes(
	layers: RouteGraph[],
	sceneId: string,
	action: 'popTo' | 'popToRoot',
	targetModuleOrSceneId?: string,
	inclusive: boolean = false,
): string[] {
	let stack: RouteGraph | null = null;
	for (let i = layers.length - 1; i >= 0; i--) {
		stack = findContainingStack(layers[i], sceneId);
		if (stack) {
			break;
		}
	}
	if (!stack || !Array.isArray(stack.children) || stack.children.length <= 1) {
		return [];
	}
	const topIndex = stack.children.length - 1;
	let stopIndex = 0;
	if (action === 'popTo') {
		if (!targetModuleOrSceneId) {
			return [];
		}
		// Match native iOS/Android top-down lookup; router.open dispatches popTo on the target sceneId,
		// so removal always starts from the stack top (topIndex), not from the dispatching sceneId.
		let targetIndex = -1;
		for (let i = topIndex; i >= 0; i--) {
			const child = stack.children[i];
			if (
				child.sceneId === targetModuleOrSceneId ||
				containsScene(child, targetModuleOrSceneId) ||
				Boolean(findSceneInGraph(child, node => node.moduleName === targetModuleOrSceneId))
			) {
				targetIndex = i;
				break;
			}
		}
		if (targetIndex < 0) {
			return [];
		}
		// Match native iOS/Android behavior: inclusive && targetIndex > 0 pops targetIndex itself.
		stopIndex = inclusive && targetIndex > 0 ? targetIndex - 1 : targetIndex;
	}
	const removed: string[] = [];
	for (let i = topIndex; i > stopIndex; i--) {
		collectScreenIds(stack.children[i], removed);
	}
	return removed;
}

function collectPresentedAboveScenes(layers: RouteGraph[], sceneId: string): string[] {
	if (!Array.isArray(layers) || layers.length <= 1) {
		return [];
	}
	const index = layers.findIndex(layer => containsScene(layer, sceneId));
	if (index < 0 || index >= layers.length - 1) {
		return [];
	}
	const removed: string[] = [];
	for (let i = layers.length - 1; i > index; i--) {
		collectScreenIds(layers[i], removed);
	}
	return removed;
}

interface BeforeRemoveEntry {
	listener: BeforeRemoveListener;
	actions?: Set<LeaveAction>;
}

function matchesAction(entry: BeforeRemoveEntry, action: LeaveAction, mode?: string): boolean {
	if (!entry.actions) {
		return true;
	}
	if (entry.actions.has(action)) {
		return true;
	}
	if (action === 'close') {
		if (mode === 'modal' && entry.actions.has('hideModal')) {
			return true;
		}
		if (mode === 'present' && entry.actions.has('dismiss')) {
			return true;
		}
		if (mode === 'normal' && entry.actions.has('pop')) {
			return true;
		}
	}
	return false;
}

function runGuardedChain(
	sceneId: string,
	action: LeaveAction,
	source: BeforeRemoveSource,
	matching: BeforeRemoveEntry[],
	executeFinalProceed: () => Promise<DispatchResult>,
): Promise<DispatchResult> {
	let finalPromise: Promise<DispatchResult> | null = null;
	const runFinal = (): Promise<DispatchResult> => {
		if (!finalPromise) {
			finalPromise = executeFinalProceed();
		}
		return finalPromise;
	};

	const runAt = async (index: number): Promise<DispatchResult> => {
		if (index >= matching.length) {
			return runFinal();
		}
		let stepProceedPromise: Promise<DispatchResult> | null = null;
		const event: BeforeRemoveEvent = {
			sceneId,
			action,
			source,
			proceed: () => {
				if (!stepProceedPromise) {
					stepProceedPromise = runAt(index + 1);
				}
				return stepProceedPromise;
			},
		};
		await matching[index].listener(event);
		if (stepProceedPromise) {
			return await stepProceedPromise;
		}
		return {
			ok: false,
			code: 'intercepted',
			sceneId,
			message: 'Navigation prevented by beforeRemove guard.',
		};
	};

	return runAt(0);
}

export default class LeaveGuardHandler {
	private listeners = new Map<string, Set<BeforeRemoveEntry>>();
	private nativeEnabledScenes = new Set<string>();
	private rootGeneration = 0;
	private dispatchFn?: (
		sceneId: string,
		action: string,
		params: DispatchParams,
	) => Promise<DispatchResult>;

	setDispatcher(
		dispatcher: (
			sceneId: string,
			action: string,
			params: DispatchParams,
		) => Promise<DispatchResult>,
	) {
		this.dispatchFn = dispatcher;
	}

	handleNativeBeforeRemoveRequests() {
		NativeEvent.onBeforeRemoveRequest(({ sceneId, action }) => {
			const generation = this.rootGeneration;
			const leaveAction = (action || 'back') as LeaveAction;
			const proceedClose = async (): Promise<DispatchResult> => {
				if (
					generation !== this.rootGeneration ||
					lifecycleHandler.getSceneState(sceneId) === 'destroyed'
				) {
					return {
						ok: false,
						code: 'superseded',
						message: 'Scene or root changed before proceed.',
					};
				}
				if (!this.dispatchFn) {
					return { ok: false, code: 'not_ready' };
				}
				return this.dispatchFn(sceneId, 'close', {
					target: 'self',
					[BYPASS_PROP]: true,
				});
			};

			const set = this.listeners.get(sceneId);
			const matching = set
				? Array.from(set).filter(entry => matchesAction(entry, leaveAction))
				: [];
			if (matching.length === 0) {
				// 异步标志位尚未同步到原生时若刚好触发侧滑/返回键，重新同步关掉原生标志并直接放行退场，避免吞掉返回操作。
				this.syncNativeEnabled(sceneId);
				if (!this.nativeEnabledScenes.has(sceneId)) {
					NativeNavigation.setBeforeRemoveEnabled(sceneId, false);
				}
				void proceedClose().catch(error => {
					console.warn('[hybrid-navigation] Native back dispatch failed.', error);
				});
				return;
			}
			void runGuardedChain(sceneId, leaveAction, 'back', matching, proceedClose).catch(error => {
				console.warn('[hybrid-navigation] Native back guard failed.', error);
			});
		});
	}

	private syncNativeEnabled(sceneId: string) {
		const set = this.listeners.get(sceneId);
		const shouldEnable =
			Boolean(set) &&
			Array.from(set!).some(entry => matchesAction(entry, 'back'));
		const isEnabled = this.nativeEnabledScenes.has(sceneId);
		if (shouldEnable === isEnabled) {
			return;
		}
		if (shouldEnable) {
			this.nativeEnabledScenes.add(sceneId);
			NativeNavigation.setBeforeRemoveEnabled(sceneId, true);
		} else {
			this.nativeEnabledScenes.delete(sceneId);
			if (lifecycleHandler.getSceneState(sceneId) !== 'destroyed') {
				NativeNavigation.setBeforeRemoveEnabled(sceneId, false);
			}
		}
	}

	addListener(
		sceneId: string,
		listener: BeforeRemoveListener,
		options?: BeforeRemoveOptions,
	): () => void {
		let set = this.listeners.get(sceneId);
		if (!set) {
			set = new Set();
			this.listeners.set(sceneId, set);
		}
		const entry: BeforeRemoveEntry = {
			listener,
			actions: options?.actions ? new Set(options.actions) : undefined,
		};
		set.add(entry);
		this.syncNativeEnabled(sceneId);

		return () => {
			const current = this.listeners.get(sceneId);
			if (!current) {
				return;
			}
			current.delete(entry);
			if (current.size === 0) {
				this.listeners.delete(sceneId);
			}
			this.syncNativeEnabled(sceneId);
		};
	}

	middleware = async (
		sceneId: string,
		action: string,
		params: DispatchParams,
		next: (sceneId: string, action: string, params: DispatchParams) => Promise<DispatchResult>,
	): Promise<DispatchResult> => {
		if (params[BYPASS_PROP] || params.bypassBeforeRemove) {
			const cleanParams: DispatchParams = { ...params };
			delete cleanParams[BYPASS_PROP];
			delete cleanParams.bypassBeforeRemove;
			return next(sceneId, action, cleanParams);
		}

		if (!GUARDED_ACTIONS.has(action as LeaveAction) || (this.listeners.size === 0 && !params[APPROVED_SCENES_PROP])) {
			return next(sceneId, action, params);
		}

		const generation = this.rootGeneration;
		const leaveAction = action as LeaveAction;
		const approved: Set<string> =
			params[APPROVED_SCENES_PROP] instanceof Set ? params[APPROVED_SCENES_PROP] : new Set();

		let candidateSceneIds: string[] = [sceneId];
		if (leaveAction === 'popTo' || leaveAction === 'popToRoot') {
			try {
				const layers = (await NativeNavigation.navigationSnapshot()).layers;
				if (Array.isArray(layers) && layers.length > 0) {
					candidateSceneIds = collectRemovedStackScenes(
						layers,
						sceneId,
						leaveAction,
						typeof params.moduleName === 'string'
							? params.moduleName
							: typeof params.to === 'string'
								? params.to
								: undefined,
						Boolean(params.inclusive),
					);
				}
			} catch {
				candidateSceneIds = [sceneId];
			}
		} else if (
			(leaveAction === 'dismiss' || leaveAction === 'hideModal') &&
			params.target !== 'self'
		) {
			try {
				const layers = (await NativeNavigation.navigationSnapshot()).layers;
				const presentedAbove = collectPresentedAboveScenes(layers, sceneId);
				if (presentedAbove.length > 0) {
					candidateSceneIds = presentedAbove;
				} else if (params.target === 'presented') {
					candidateSceneIds = [];
				}
			} catch {
				candidateSceneIds = params.target === 'presented' ? [] : [sceneId];
			}
		}

		let guardedSceneId: string | null = null;
		let matching: BeforeRemoveEntry[] = [];
		for (const candidateId of candidateSceneIds) {
			if (approved.has(candidateId)) {
				continue;
			}
			const set = this.listeners.get(candidateId);
			if (!set || set.size === 0) {
				continue;
			}
			let mode: string | undefined;
			const needsMode = leaveAction === 'close' && Array.from(set).some(({ actions }) =>
				actions && !actions.has('close') &&
				(actions.has('pop') || actions.has('dismiss') || actions.has('hideModal')),
			);
			if (needsMode) {
				const { layers } = await NativeNavigation.navigationSnapshot();
				for (const layer of layers) {
					const scene = findSceneInGraph(layer, node => node.sceneId === candidateId);
					if (scene) {
						mode = scene.mode;
						break;
					}
				}
			}
			const hits = Array.from(set).filter(entry =>
				matchesAction(entry, leaveAction, mode),
			);
			if (hits.length > 0) {
				guardedSceneId = candidateId;
				matching = hits;
				break;
			}
		}

		if (generation !== this.rootGeneration) {
			return { ok: false, code: 'superseded' };
		}
		if (!guardedSceneId || matching.length === 0) {
			const cleanParams: DispatchParams = { ...params };
			delete cleanParams[APPROVED_SCENES_PROP];
			return next(sceneId, action, cleanParams);
		}

		const isMultiScene = candidateSceneIds.length > 1;
		const targetGuardedSceneId = guardedSceneId;
		const explicitSource = params[BEFORE_REMOVE_SOURCE_PROP];
		const source: BeforeRemoveSource = isBeforeRemoveSource(explicitSource)
			? explicitSource
			: targetGuardedSceneId !== sceneId
				? 'external'
				: 'self';

		return runGuardedChain(targetGuardedSceneId, leaveAction, source, matching, async () => {
			if (
				generation !== this.rootGeneration ||
				lifecycleHandler.getSceneState(targetGuardedSceneId) === 'destroyed'
			) {
				return {
					ok: false,
					code: 'superseded',
					message: 'Scene or root changed before proceed.',
				};
			}
			if (!this.dispatchFn) {
				return { ok: false, code: 'not_ready' };
			}
			if (isMultiScene) {
				const nextApproved = new Set(approved);
				nextApproved.add(targetGuardedSceneId);
				return this.dispatchFn(sceneId, action, {
					...params,
					[APPROVED_SCENES_PROP]: nextApproved,
				});
			}
			return this.dispatchFn(sceneId, action, {
				...params,
				[BYPASS_PROP]: true,
			});
		});
	};

	onSceneDestroyed(sceneId: string) {
		this.listeners.delete(sceneId);
		this.nativeEnabledScenes.delete(sceneId);
	}

	onRootReset() {
		this.rootGeneration += 1;
		this.listeners.clear();
		this.nativeEnabledScenes.clear();
	}
}

export const leaveGuardHandler = new LeaveGuardHandler();
