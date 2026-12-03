import NativeNavigation, { DispatchResultWire } from '../NativeNavigation';
import { NavigationItem } from '../Options';
import type { BuildInLayout, DispatchResult, DispatchResultCode, Layout } from '../Route';
import { leaveGuardHandler, BEFORE_REMOVE_SOURCE_PROP } from './LeaveGuardHandler';
import { closeWithExitHandler } from './SceneExitHandler';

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
	layout?: BuildInLayout | Layout;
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
	private interceptors: NavigationInterceptor[] = [];

	async dispatch(
		sceneId: string,
		action: string,
		params: DispatchParams,
	): Promise<DispatchResult> {
		return leaveGuardHandler.middleware(sceneId, action, params, this.dispatchApproved);
	}

	private dispatchApproved = async (
		sceneId: string,
		action: string,
		params: DispatchParams,
	): Promise<DispatchResult> => {
		const { [BEFORE_REMOVE_SOURCE_PROP]: _source, ...nativeParams } = params;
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
			normalizeDispatchResult(await NativeNavigation.dispatch(sceneId, action, nativeParams));
		const closingOwnLayer = params.target === 'self' && (action === 'dismiss' || action === 'hideModal');
		return action === 'close' || closingOwnLayer
			? closeWithExitHandler(sceneId, dispatchNative)
			: dispatchNative();
	};

	private async intercept(action: string, params: InterceptParams): Promise<boolean> {
		for (const interceptor of this.interceptors.slice()) {
			const result = interceptor(action, params);
			const intercepted = result instanceof Promise ? await result : result;
			if (intercepted) {
				return true;
			}
		}
		return false;
	}

	addInterceptor(interceptor: NavigationInterceptor) {
		this.interceptors.push(interceptor);
	}

	removeInterceptor(interceptor: NavigationInterceptor) {
		this.interceptors = this.interceptors.filter(item => item !== interceptor);
	}
}

export const dispatchHandler = new DispatchCommandHandler();
