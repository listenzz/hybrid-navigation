import NativeNavigation, { DispatchResultWire } from '../NativeNavigation';
import { NavigationItem } from '../Options';
import type { DispatchResult, DispatchResultCode } from '../Route';
import { leaveGuardHandler, type DispatchGuardOptions } from './LeaveGuardHandler';
import { closeWithExitHandler, getPendingExit } from './SceneExitHandler';

const VALID_DISPATCH_CODES = new Set<DispatchResultCode>([
	'ok',
	'intercepted',
	'scene_not_found',
	'already_presenting',
	'covered',
	'not_ready',
	'superseded',
	'invalid_action',
	'host_unavailable',
]);

export function normalizeDispatchResult(
	wire: DispatchResultWire | null | undefined,
): DispatchResult {
	if (!wire) {
		return { ok: false, code: 'invalid_action' };
	}
	const code: DispatchResultCode = VALID_DISPATCH_CODES.has(wire.code as DispatchResultCode)
		? (wire.code as DispatchResultCode)
		: wire.ok
			? 'ok'
			: 'invalid_action';
	return {
		ok: Boolean(wire.ok),
		code,
		...(wire.message && { message: wire.message }),
		...(wire.sceneId && { sceneId: wire.sceneId }),
	};
}

export interface DispatchParams {
	animated?: boolean;
	enabled?: boolean;
	moduleName?: string;
	from?: string | number;
	to?: string | number;
	popToRoot?: boolean;
	requestCode?: number;
	props?: object;
	options?: NavigationItem;
	[index: string]: any;
}

export interface InterceptParams {
	sceneId: string;
	from?: number | string;
	to?: number | string;
	props?: object;
}

export type NavigationInterceptor = (
	action: string,
	params: InterceptParams,
) => boolean | Promise<boolean>;

export default class DispatchCommandHandler {
	private interceptors: Array<{ fn: NavigationInterceptor }> = [];

	async dispatch(
		sceneId: string,
		action: string,
		params: DispatchParams,
		options?: DispatchGuardOptions,
	): Promise<DispatchResult> {
		if (action === 'close') {
			const pendingExit = getPendingExit(sceneId);
			if (pendingExit) {
				return pendingExit;
			}
		}
		return leaveGuardHandler.middleware(sceneId, action, params, this.dispatchApproved, options);
	}

	private dispatchApproved = async (
		sceneId: string,
		action: string,
		params: DispatchParams,
	): Promise<DispatchResult> => {
		const { from, to, props } = params;
		const intercepted = await this.intercept(action, {
			sceneId,
			from,
			to,
			props,
		});

		if (intercepted) {
			return { ok: false, code: 'intercepted' };
		}
		const dispatchNative = async () =>
			normalizeDispatchResult(await NativeNavigation.dispatch(sceneId, action, params));
		if (action === 'close') {
			return closeWithExitHandler(sceneId, dispatchNative);
		}
		if (action === 'dismiss') {
			const pendingExit = getPendingExit(sceneId);
			if (pendingExit && params.target !== 'presented') {
				const plan = await NativeNavigation.planRemoval(sceneId, 'dismiss', params);
				if (
					plan.status === 'ok' &&
					plan.dismissTarget === 'self' &&
					plan.sceneIds.length === 1 &&
					plan.sceneIds[0] === sceneId
				) {
					return pendingExit;
				}
			}
		}
		return dispatchNative();
	};

	private async intercept(action: string, params: InterceptParams): Promise<boolean> {
		for (const { fn } of this.interceptors.slice()) {
			const result = fn(action, params);
			const intercepted = result instanceof Promise ? await result : result;
			if (intercepted) {
				return true;
			}
		}
		return false;
	}

	addInterceptor(interceptor: NavigationInterceptor): () => void {
		const entry = { fn: interceptor };
		this.interceptors.push(entry);
		return () => {
			const index = this.interceptors.indexOf(entry);
			if (index >= 0) {
				this.interceptors.splice(index, 1);
			}
		};
	}
}

export const dispatchHandler = new DispatchCommandHandler();
