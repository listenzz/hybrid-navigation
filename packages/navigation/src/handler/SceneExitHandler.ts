import NativeNavigation from '../NativeNavigation';
import type {
	DispatchResult,
	RouteGraph,
	SceneExitHandler,
	SceneExitRestoreReason,
} from '../Route';

const handlers = new Map<string, SceneExitHandler[]>();
const pending = new Map<string, Promise<DispatchResult>>();

export function registerExitHandler(sceneId: string, handler: SceneExitHandler) {
	const stack = handlers.get(sceneId) ?? [];
	stack.push(handler);
	handlers.set(sceneId, stack);
	return () => {
		const index = stack.indexOf(handler);
		if (index >= 0) stack.splice(index, 1);
		if (!stack.length && handlers.get(sceneId) === stack) handlers.delete(sceneId);
	};
}

// Presented layers and navigation stacks cover the siblings below them.
function findCoverage(nodes: RouteGraph[], sceneId: string, stacked: boolean): boolean | undefined {
	for (const [index, node] of nodes.entries()) {
		const childCovered =
			node.sceneId === sceneId
				? false
				: findCoverage(node.children ?? [], sceneId, node.layout === 'stack');
		if (childCovered !== undefined) {
			return childCovered || (stacked && index < nodes.length - 1);
		}
	}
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
	const { layers } = await NativeNavigation.navigationSnapshot();
	if (findCoverage(layers, sceneId, true)) return { ok: false, code: 'covered' };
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

export function closeWithExitHandler(sceneId: string, close: () => Promise<DispatchResult>) {
	const existing = pending.get(sceneId);
	if (existing) return existing;
	const stack = handlers.get(sceneId);
	const handler = stack?.[stack.length - 1];
	if (!handler) return close();

	const request = exitAndClose(sceneId, handler, close).finally(() => pending.delete(sceneId));
	pending.set(sceneId, request);
	return request;
}
