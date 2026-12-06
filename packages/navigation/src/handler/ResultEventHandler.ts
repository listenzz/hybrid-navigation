import type { CancelReason, NavigationResult, ResultMap } from '../Route';
import NativeEvent from '../NativeEvent';
import NativeNavigation from '../NativeNavigation';
import { lifecycleHandler } from './LifecycleEventHandler';

const nativeConstants = NativeNavigation.getConstants();
export const RESULT_OK = nativeConstants.RESULT_OK;
export const RESULT_CANCEL = 0 as const;

export type ResultEventListener<T = unknown> = (result: NavigationResult<T>) => void;
export type PreparedResult<T = unknown> = {
	promise: Promise<NavigationResult<T>>;
	cancel: () => void;
};

export default class ResultEventHandler {
	private listenerRecords = new Map<string, Map<number, Array<ResultEventListener<any>>>>();

	handleComponentResult() {
		NativeEvent.onResult(({ sceneId, requestCode, resultCode, resultData }) => {
			const sceneRecords = this.listenerRecords.get(sceneId);
			const listeners = sceneRecords?.get(requestCode);
			if (listeners && sceneRecords) {
				sceneRecords.delete(requestCode);
				if (sceneRecords.size === 0) {
					this.listenerRecords.delete(sceneId);
				}
				const result: NavigationResult<any> =
					resultCode === RESULT_CANCEL
						? { status: 'cancel', code: 0, reason: 'dismissed' }
						: { status: 'ok', code: resultCode, data: resultData ?? null };
				for (const listener of listeners.slice()) {
					try {
						listener(result);
					} catch (error) {
						console.error('[hybrid-navigation] Result listener threw an error.', error);
					}
				}
			}
		});
	}

	private addResultEventListener(
		sceneId: string,
		requestCode: number,
		listener: ResultEventListener<any>,
	) {
		let sceneRecords = this.listenerRecords.get(sceneId);
		if (!sceneRecords) {
			sceneRecords = new Map();
			this.listenerRecords.set(sceneId, sceneRecords);
		}

		let listeners = sceneRecords.get(requestCode);
		if (!listeners) {
			listeners = [];
			sceneRecords.set(requestCode, listeners);
		}

		listeners.push(listener);
	}

	private removeResultEventListener(
		sceneId: string,
		requestCode: number,
		listener: ResultEventListener<any>,
	) {
		const sceneRecords = this.listenerRecords.get(sceneId);
		const listeners = sceneRecords?.get(requestCode);
		if (!listeners || !sceneRecords) {
			return;
		}

		const index = listeners.indexOf(listener);
		if (index >= 0) {
			listeners.splice(index, 1);
		}
		if (listeners.length === 0) {
			sceneRecords.delete(requestCode);
			if (sceneRecords.size === 0) {
				this.listenerRecords.delete(sceneId);
			}
		}
	}

	invalidateResultEventListener(sceneId: string, reason: CancelReason = 'unmounted') {
		const sceneRecords = this.listenerRecords.get(sceneId);
		if (!sceneRecords) {
			return;
		}
		this.listenerRecords.delete(sceneId);
		const cancelled: NavigationResult<never> = {
			status: 'cancel',
			code: RESULT_CANCEL,
			reason,
		};
		for (const listeners of sceneRecords.values()) {
			for (const listener of listeners.slice()) {
				try {
					listener(cancelled);
				} catch (error) {
					console.error('[hybrid-navigation] Result listener threw an error.', error);
				}
			}
		}
	}

	invalidateAll(reason: CancelReason = 'root_reset') {
		const allRecords = this.listenerRecords;
		this.listenerRecords = new Map();
		const cancelled: NavigationResult<never> = {
			status: 'cancel',
			code: RESULT_CANCEL,
			reason,
		};
		for (const sceneRecords of allRecords.values()) {
			for (const listeners of sceneRecords.values()) {
				for (const listener of listeners.slice()) {
					try {
						listener(cancelled);
					} catch (error) {
						console.error('[hybrid-navigation] Result listener threw an error.', error);
					}
				}
			}
		}
	}

	prepareResult<T = unknown>(sceneId: string, requestCode: number): PreparedResult<T> {
		if (lifecycleHandler.getSceneState(sceneId) === 'destroyed') {
			return {
				promise: Promise.resolve({
					status: 'cancel',
					code: RESULT_CANCEL,
					reason: 'unmounted',
				}),
				cancel: () => {},
			};
		}

		let settled = false;
		let listenerRef: ResultEventListener<T> | undefined;
		const promise = new Promise<NavigationResult<T>>(resolve => {
			const listener: ResultEventListener<T> = result => {
				if (settled) {
					return;
				}
				settled = true;
				this.removeResultEventListener(sceneId, requestCode, listener);
				resolve(result);
			};
			listenerRef = listener;
			this.addResultEventListener(sceneId, requestCode, listener);
		});

		const cancel = () => {
			if (settled) {
				return;
			}
			settled = true;
			if (listenerRef) {
				this.removeResultEventListener(sceneId, requestCode, listenerRef);
			}
		};

		return { promise, cancel };
	}

	normalizePendingResult<T extends ResultMap = ResultMap>(pending: {
		code: number;
		data?: T | null;
	}): { code: number; data: T | null } {
		const { code } = pending;
		const data = pending.data ?? null;
		if (code < RESULT_OK) {
			console.warn(
				'`resultCode` can only be `RESULT_OK`, `RESULT_CANCEL` or an integer greater than 0.',
			);
		}
		if (data !== null && (typeof data !== 'object' || Array.isArray(data))) {
			console.warn('`setResult` data must be a plain object or null.');
			return { code, data: null };
		}
		return { code, data };
	}

	setResult<T extends ResultMap = ResultMap>(
		sceneId: string,
		resultCode: number,
		data: T | null = null,
	): void {
		const normalized = this.normalizePendingResult({ code: resultCode, data });
		NativeNavigation.setResult(sceneId, normalized.code, normalized.data);
	}
}

export const resultHandler = new ResultEventHandler();
