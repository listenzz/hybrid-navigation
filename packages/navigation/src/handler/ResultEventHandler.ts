import type { CancelReason, NavigationResult, ResultMap } from '../Route';
import NativeEvent from '../NativeEvent';
import NativeNavigation from '../NativeNavigation';

export const { RESULT_CANCEL, RESULT_OK, RESULT_BLOCK } = NativeNavigation.getConstants();

export type ResultType = unknown;
export type ResultEventListener<T = unknown> = (result: NavigationResult<T>) => void;
export type PreparedResult<T = unknown> = {
	promise: Promise<NavigationResult<T>>;
	cancel: () => void;
};

export default class ResultEventHandler {
	private listenerRecords: Record<string, Record<number, Array<ResultEventListener<any>>>> = {};

	handleComponentResult() {
		NativeEvent.onResult(({ sceneId, requestCode, resultCode, resultData }) => {
			const listeners = this.listenerRecords[sceneId]?.[requestCode];
			if (listeners) {
				delete this.listenerRecords[sceneId][requestCode];
				if (Object.keys(this.listenerRecords[sceneId]).length === 0) {
					delete this.listenerRecords[sceneId];
				}
				const result: NavigationResult<any> =
					resultCode === RESULT_CANCEL
						? { status: 'cancel', code: RESULT_CANCEL, reason: 'dismissed' }
						: { status: 'ok', code: resultCode, data: resultData };
				listeners.forEach(l => l(result));
			}
		});
	}

	private addResultEventListener(
		sceneId: string,
		requestCode: number,
		listener: ResultEventListener<any>,
	) {
		if (!this.listenerRecords[sceneId]) {
			this.listenerRecords[sceneId] = {};
		}

		if (!this.listenerRecords[sceneId][requestCode]) {
			this.listenerRecords[sceneId][requestCode] = [];
		}

		this.listenerRecords[sceneId][requestCode].push(listener);
	}

	private removeResultEventListener(
		sceneId: string,
		requestCode: number,
		listener: ResultEventListener<any>,
	) {
		const sceneRecords = this.listenerRecords[sceneId];
		const listeners = sceneRecords?.[requestCode];
		if (!listeners) {
			return;
		}

		const nextListeners = listeners.filter(l => l !== listener);
		if (nextListeners.length > 0) {
			sceneRecords[requestCode] = nextListeners;
		} else {
			delete sceneRecords[requestCode];
			if (Object.keys(sceneRecords).length === 0) {
				delete this.listenerRecords[sceneId];
			}
		}
	}

	invalidateResultEventListener(sceneId: string, reason: CancelReason = 'unmounted') {
		const sceneRecords = this.listenerRecords[sceneId];
		if (!sceneRecords) {
			return;
		}
		delete this.listenerRecords[sceneId];
		const cancelled: NavigationResult<never> = {
			status: 'cancel',
			code: RESULT_CANCEL,
			reason,
		};
		for (const listeners of Object.values(sceneRecords)) {
			listeners.forEach(l => l(cancelled));
		}
	}

	invalidateAll(reason: CancelReason = 'root_reset') {
		const allRecords = this.listenerRecords;
		this.listenerRecords = {};
		const cancelled: NavigationResult<never> = {
			status: 'cancel',
			code: RESULT_CANCEL,
			reason,
		};
		for (const sceneRecords of Object.values(allRecords)) {
			for (const listeners of Object.values(sceneRecords)) {
				listeners.forEach(l => l(cancelled));
			}
		}
	}

	prepareResult<T = unknown>(sceneId: string, requestCode: number): PreparedResult<T> {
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

	waitResult<T = unknown>(sceneId: string, requestCode: number): Promise<NavigationResult<T>> {
		return this.prepareResult<T>(sceneId, requestCode).promise;
	}
}

export const resultHandler = new ResultEventHandler();
