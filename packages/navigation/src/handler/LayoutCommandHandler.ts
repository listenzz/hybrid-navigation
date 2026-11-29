import type { BuildInLayout, DispatchResult, Layout, SetRootOptions } from '../Route';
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
			onWillSetRoot?.();
			for (const listener of this.listeners.slice()) {
				listener.willSetRoot?.();
			}
		});
		NativeEvent.didSetRoot(() => {
			for (const listener of this.listeners.slice()) {
				listener.didSetRoot?.();
			}
		});
	}

	async setRoot(
		layout: BuildInLayout | Layout,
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
