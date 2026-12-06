import NativeEvent from '../NativeEvent';
import NativeNavigation, { type RemovalPlanWire } from '../NativeNavigation';
import type {
	BeforeRemoveEvent,
	BeforeRemoveListener,
	BeforeRemoveOptions,
	BeforeRemoveSource,
	DispatchResult,
	LeaveAction,
} from '../Route';
import type { DispatchParams } from './DispatchCommandHandler';
import { lifecycleHandler } from './LifecycleEventHandler';

const GUARDED_ACTIONS = new Set<LeaveAction>([
	'pop',
	'popTo',
	'popToRoot',
	'dismiss',
	'close',
	'redirectTo',
]);

type EffectiveCloseAction = 'pop' | 'dismiss';

interface BeforeRemoveEntry {
	listener: BeforeRemoveListener;
	actions?: Set<LeaveAction>;
}

export interface DispatchGuardOptions {
	source?: BeforeRemoveSource;
}

function matchesAction(
	entry: BeforeRemoveEntry,
	action: LeaveAction,
	effectiveCloseAction?: EffectiveCloseAction,
): boolean {
	if (!entry.actions || entry.actions.has(action)) {
		return true;
	}
	return (
		(action === 'close' || action === 'back') &&
		Boolean(effectiveCloseAction && entry.actions.has(effectiveCloseAction))
	);
}

function runGuardedChain(
	sceneId: string,
	action: LeaveAction,
	source: BeforeRemoveSource,
	matching: BeforeRemoveEntry[],
	isEntryActive: (entry: BeforeRemoveEntry) => boolean,
	onEntryApproved: (entry: BeforeRemoveEntry) => void,
	executeFinalProceed: () => Promise<DispatchResult>,
	holdSceneIds: Iterable<string>,
): Promise<DispatchResult> {
	let finalPromise: Promise<DispatchResult> | null = null;
	const runFinal = () => {
		if (!finalPromise) {
			finalPromise = executeFinalProceed();
		}
		return finalPromise;
	};

	const runAt = async (index: number): Promise<DispatchResult> => {
		if (index >= matching.length) {
			return runFinal();
		}
		const entry = matching[index];
		if (!isEntryActive(entry)) {
			return runAt(index + 1);
		}
		let stepProceedPromise: Promise<DispatchResult> | null = null;
		let settledWithoutProceed = false;
		const event: BeforeRemoveEvent = {
			sceneId,
			action,
			source,
			proceed: () => {
				if (settledWithoutProceed) {
					if (__DEV__) {
						console.warn(
							`[hybrid-navigation] event.proceed() was called after the beforeRemove listener for scene "${sceneId}" already settled. Return a Promise (use async/await) while awaiting confirmation.`,
						);
					}
					return Promise.resolve({
						ok: false,
						code: 'intercepted',
						sceneId,
						message: 'Navigation prevented by beforeRemove guard.',
					});
				}
				if (!stepProceedPromise) {
					onEntryApproved(entry);
					const releaseHold = lifecycleHandler.holdVisible(holdSceneIds);
					stepProceedPromise = runAt(index + 1).finally(releaseHold);
				}
				return stepProceedPromise;
			},
		};
		try {
			await entry.listener(event);
		} finally {
			if (!stepProceedPromise) {
				settledWithoutProceed = true;
			}
		}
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
	private exitHandlerScenes = new Set<string>();
	private nativePolicies = new Map<string, string>();
	private activeNativeBackScenes = new Set<string>();
	private rootGeneration = 0;

	handleNativeBeforeRemoveRequests(
		onNativeBack: (sceneId: string) => Promise<DispatchResult>,
	) {
		NativeEvent.onBeforeRemoveRequest(({ sceneId }) => {
			if (this.activeNativeBackScenes.has(sceneId)) {
				return;
			}
			this.activeNativeBackScenes.add(sceneId);
			onNativeBack(sceneId)
				.catch(error => {
					console.warn('[hybrid-navigation] Native back dispatch failed.', error);
				})
				.finally(() => {
					this.activeNativeBackScenes.delete(sceneId);
				});
		});
	}

	setExitHandlerActive(sceneId: string, active: boolean) {
		const had = this.exitHandlerScenes.has(sceneId);
		if (had === active) {
			return;
		}
		if (active) {
			this.exitHandlerScenes.add(sceneId);
		} else {
			this.exitHandlerScenes.delete(sceneId);
		}
		this.syncNativePolicy(sceneId);
	}

	private syncNativePolicy(sceneId: string) {
		const set = this.listeners.get(sceneId);
		let interceptPop = false;
		let interceptDismiss = this.exitHandlerScenes.has(sceneId);
		if (set) {
			for (const entry of set) {
				if (!interceptPop && matchesAction(entry, 'back', 'pop')) {
					interceptPop = true;
				}
				if (!interceptDismiss && matchesAction(entry, 'back', 'dismiss')) {
					interceptDismiss = true;
				}
				if (interceptPop && interceptDismiss) {
					break;
				}
			}
		}

		const nextKey = `${interceptPop ? 1 : 0}:${interceptDismiss ? 1 : 0}`;
		const prevKey = this.nativePolicies.get(sceneId) ?? '0:0';
		if (nextKey === prevKey) {
			return;
		}
		if (nextKey === '0:0') {
			this.nativePolicies.delete(sceneId);
		} else {
			this.nativePolicies.set(sceneId, nextKey);
		}
		if (lifecycleHandler.getSceneState(sceneId) !== 'destroyed') {
			NativeNavigation.setBeforeRemovePolicy(sceneId, interceptPop, interceptDismiss);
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
		this.syncNativePolicy(sceneId);

		return () => {
			const current = this.listeners.get(sceneId);
			if (!current) {
				return;
			}
			current.delete(entry);
			if (current.size === 0) {
				this.listeners.delete(sceneId);
			}
			this.syncNativePolicy(sceneId);
		};
	}

	private async fetchRemovalPlan(
		sceneId: string,
		action: string,
		params: DispatchParams,
		pinnedDismissTarget?: 'self' | 'presented',
	): Promise<RemovalPlanWire> {
		const planParams =
			pinnedDismissTarget && !params.target
				? { ...params, target: pinnedDismissTarget }
				: params;
		try {
			return await NativeNavigation.planRemoval(sceneId, action, planParams);
		} catch {
			return { status: 'noop', sceneIds: [] };
		}
	}

	middleware = async (
		sceneId: string,
		action: string,
		params: DispatchParams,
		next: (sceneId: string, action: string, params: DispatchParams) => Promise<DispatchResult>,
		options?: DispatchGuardOptions,
	): Promise<DispatchResult> => {
		if (params.bypassBeforeRemove) {
			const cleanParams: DispatchParams = { ...params };
			delete cleanParams.bypassBeforeRemove;
			return next(sceneId, action, cleanParams);
		}

		const isSwitchTabPopToRoot = action === 'switchTab' && params.popToRoot === true;
		const isGuardedAction = GUARDED_ACTIONS.has(action as LeaveAction) || isSwitchTabPopToRoot;
		if (!isGuardedAction || this.listeners.size === 0) {
			return next(sceneId, action, params);
		}

		const generation = this.rootGeneration;
		const leaveAction: LeaveAction = isSwitchTabPopToRoot
			? 'popToRoot'
			: options?.source === 'back' && action === 'close'
				? 'back'
				: (action as LeaveAction);
		const approvedEntries = new Set<BeforeRemoveEntry>();
		let pinnedDismissTarget: 'self' | 'presented' | undefined;
		let expectedTopSceneId: string | undefined;

		const withPinnedTarget = (): DispatchParams =>
			pinnedDismissTarget && !params.target
				? { ...params, target: pinnedDismissTarget }
				: params;

		const resolveNext = async (): Promise<DispatchResult> => {
			const plan = await this.fetchRemovalPlan(sceneId, action, params, pinnedDismissTarget);
			if (generation !== this.rootGeneration) {
				return { ok: false, code: 'superseded' };
			}
			if (plan.status === 'covered') {
				return { ok: false, code: 'covered', message: 'Target scene is covered.' };
			}
			if (plan.status !== 'ok') {
				return next(sceneId, action, withPinnedTarget());
			}

			const candidates = Array.isArray(plan.sceneIds) ? plan.sceneIds : [];
			if (leaveAction === 'pop' && expectedTopSceneId && !candidates.includes(expectedTopSceneId)) {
				return {
					ok: false,
					code: 'covered',
					message: 'Target scene is covered before proceed.',
				};
			}
			if (
				(plan.dismissTarget === 'self' || plan.dismissTarget === 'presented') &&
				!params.target
			) {
				pinnedDismissTarget = plan.dismissTarget;
			}
			const effectiveCloseAction =
				plan.effectiveAction === 'pop' || plan.effectiveAction === 'dismiss'
					? plan.effectiveAction
					: undefined;

			let guardedSceneId: string | null = null;
			let matching: BeforeRemoveEntry[] = [];
			for (const candidateId of candidates) {
				const set = this.listeners.get(candidateId);
				if (!set || set.size === 0) {
					continue;
				}
				const hits = Array.from(set).filter(
					entry =>
						!approvedEntries.has(entry) &&
						matchesAction(entry, leaveAction, effectiveCloseAction),
				);
				if (hits.length > 0) {
					guardedSceneId = candidateId;
					matching = hits;
					break;
				}
			}

			if (!guardedSceneId) {
				return next(sceneId, action, withPinnedTarget());
			}

			const targetGuardedSceneId = guardedSceneId;
			const resolvedSource: BeforeRemoveSource =
				options?.source ?? (targetGuardedSceneId !== sceneId ? 'external' : 'self');
			const holdSceneIds = new Set<string>([sceneId, targetGuardedSceneId, ...candidates]);

			return runGuardedChain(
				targetGuardedSceneId,
				leaveAction,
				resolvedSource,
				matching,
				entry => Boolean(this.listeners.get(targetGuardedSceneId)?.has(entry)),
				entry => {
					approvedEntries.add(entry);
				},
				async () => {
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
					if (leaveAction === 'pop') {
						expectedTopSceneId = targetGuardedSceneId;
					}
					return resolveNext();
				},
				holdSceneIds,
			);
		};

		return resolveNext();
	};

	onSceneDestroyed(sceneId: string) {
		this.listeners.delete(sceneId);
		this.exitHandlerScenes.delete(sceneId);
		this.nativePolicies.delete(sceneId);
		this.activeNativeBackScenes.delete(sceneId);
	}

	onRootReset() {
		this.rootGeneration += 1;
		this.listeners.clear();
		this.exitHandlerScenes.clear();
		this.nativePolicies.clear();
		this.activeNativeBackScenes.clear();
	}
}

export const leaveGuardHandler = new LeaveGuardHandler();
