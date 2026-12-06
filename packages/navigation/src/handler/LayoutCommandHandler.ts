import type { DispatchResult, Layout, SetRootOptions } from '../Route';
import NativeEvent from '../NativeEvent';
import NativeNavigation from '../NativeNavigation';
import { normalizeDispatchResult } from './DispatchCommandHandler';

export type RootLayoutListener = () => void;

type RootLayoutSubscriptionRecord = {
	willSetRoot?: RootLayoutListener;
	didSetRoot?: RootLayoutListener;
};

export default class LayoutCommandHandler {
	private listeners: RootLayoutSubscriptionRecord[] = [];

	handleRootLayoutChange(onWillSetRoot?: () => void) {
		NativeEvent.willSetRoot(() => {
			try {
				onWillSetRoot?.();
			} catch (error) {
				console.error('[hybrid-navigation] Root reset cleanup threw an error.', error);
			}
			for (const listener of this.listeners.slice()) {
				try {
					listener.willSetRoot?.();
				} catch (error) {
					console.error('[hybrid-navigation] willSetRoot listener threw an error.', error);
				}
			}
		});
		NativeEvent.didSetRoot(() => {
			for (const listener of this.listeners.slice()) {
				try {
					listener.didSetRoot?.();
				} catch (error) {
					console.error('[hybrid-navigation] didSetRoot listener threw an error.', error);
				}
			}
		});
	}

	async setRoot(
		layout: Layout,
		options?: SetRootOptions,
	): Promise<DispatchResult> {
		const sticky = Boolean(options?.stickyAndroid);
		const wire = await NativeNavigation.setRoot(layout, sticky);
		return normalizeDispatchResult(wire);
	}

	addRootLayoutUpdateListener(
		willSetRoot?: RootLayoutListener,
		didSetRoot?: RootLayoutListener,
	): () => void {
		const record: RootLayoutSubscriptionRecord = { willSetRoot, didSetRoot };
		this.listeners.push(record);
		return () => {
			this.listeners = this.listeners.filter(item => item !== record);
		};
	}
}

export const layoutHandler = new LayoutCommandHandler();
