import NativeNavigation from '../NativeNavigation';
import { lifecycleHandler } from './LifecycleEventHandler';
import type {
	DispatchResult,
	SceneExitHandler,
	SceneExitRestoreReason,
} from '../Route';

type PresenceListener = (sceneId: string, active: boolean) => void;

const handlers = new Map<string, SceneExitHandler[]>();
const pending = new Map<string, Promise<DispatchResult>>();
let presenceListener: PresenceListener | null = null;

export function setExitHandlerPresenceListener(listener: PresenceListener | null) {
	presenceListener = listener;
}

export function registerExitHandler(sceneId: string, handler: SceneExitHandler) {
	const stack = handlers.get(sceneId) ?? [];
	const wasEmpty = stack.length === 0;
	stack.push(handler);
	handlers.set(sceneId, stack);
	if (wasEmpty) {
		presenceListener?.(sceneId, true);
	}
	return () => {
		const index = stack.indexOf(handler);
		if (index >= 0) stack.splice(index, 1);
		if (!stack.length && handlers.get(sceneId) === stack) {
			handlers.delete(sceneId);
			presenceListener?.(sceneId, false);
		}
	};
}

async function playExit(handler: SceneExitHandler) {
	const animation = handler.onExit();
	const timeout = handler.exitTimeoutMs ?? 1200;
	if (!animation || timeout <= 0) return animation;

	let timer: ReturnType<typeof setTimeout> | undefined;
	try {
		await Promise.race([
			animation,
			new Promise<void>((_, reject) => {
				timer = setTimeout(
					() => reject(new Error('Scene exit animation timed out.')),
					timeout,
				);
			}),
		]);
	} finally {
		clearTimeout(timer);
	}
}

async function exitAndClose(
	sceneId: string,
	handler: SceneExitHandler,
	close: () => Promise<DispatchResult>,
): Promise<DispatchResult> {
	if (lifecycleHandler.getSceneState(sceneId) === 'destroyed') {
		return { ok: false, code: 'scene_not_found' };
	}
	const plan = await NativeNavigation.planRemoval(sceneId, 'close', {});
	if (plan.status === 'scene_not_found') return { ok: false, code: 'scene_not_found' };
	if (plan.status === 'covered') return { ok: false, code: 'covered' };
	if (plan.status !== 'ok') {
		return { ok: false, code: 'invalid_action', message: 'Target scene cannot be closed.' };
	}
	if (!handlers.get(sceneId)?.includes(handler)) return close();

	function restore(reason: SceneExitRestoreReason) {
		if (handlers.get(sceneId)?.includes(handler)) handler.onRestore?.(reason);
	}

	try {
		await playExit(handler);
	} catch (error) {
		restore('exit_error');
		return { ok: false, code: 'invalid_action', message: String(error) };
	}

	if (lifecycleHandler.getSceneState(sceneId) === 'destroyed') {
		return { ok: false, code: 'scene_not_found' };
	}

	// Native closeSelf rechecks coverage before committing the supplied result.
	let result: DispatchResult;
	try {
		result = await close();
	} catch (error) {
		restore('invalid_action');
		throw error;
	}
	if (!result.ok) restore(result.code);
	return result;
}

export function cleanupSceneExitHandler(sceneId: string) {
	const hadHandler = handlers.delete(sceneId);
	pending.delete(sceneId);
	if (hadHandler) {
		presenceListener?.(sceneId, false);
	}
}

export function clearExitHandlers() {
	handlers.clear();
	pending.clear();
}

export function getPendingExit(sceneId: string): Promise<DispatchResult> | undefined {
	return pending.get(sceneId);
}

export function closeWithExitHandler(
	sceneId: string,
	close: () => Promise<DispatchResult>,
): Promise<DispatchResult> {
	const existing = pending.get(sceneId);
	if (existing) {
		return existing;
	}
	const stack = handlers.get(sceneId);
	const handler = stack?.[stack.length - 1];
	if (!handler) return close();

	const promise = exitAndClose(sceneId, handler, close).finally(() => {
		if (pending.get(sceneId) === promise) {
			pending.delete(sceneId);
		}
	});
	pending.set(sceneId, promise);
	return promise;
}
