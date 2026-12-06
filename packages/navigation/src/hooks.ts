import {
	useCallback,
	useContext,
	useEffect,
	useEffectEvent,
	useLayoutEffect,
	useSyncExternalStore,
} from 'react';
import { registerExitHandler } from './handler/SceneExitHandler';
import { Navigator, NavigationContext } from './Navigator';
import type {
	BeforeRemoveListener,
	BeforeRemoveOptions,
	RouteName,
	SceneExitHandler,
	SceneExitRestoreReason,
	SceneLifecycleState,
} from './Route';

export type VisibleEffectCallback = () => void | (() => void);

export function useNavigator<Name extends RouteName = RouteName>(): Navigator<Name> {
	const navigator = useContext<Navigator<Name> | null>(NavigationContext);
	if (!navigator) {
		throw new Error(
			'[hybrid-navigation] useNavigator() must be used inside a screen registered with Navigation.registerComponent().',
		);
	}
	return navigator;
}

const selectSceneState = (state: SceneLifecycleState) => state;
const selectSceneVisible = (state: SceneLifecycleState) => state === 'visible';

function useSceneLifecycleStore<T>(selector: (state: SceneLifecycleState) => T): T {
	const navigator = useNavigator();
	const subscribe = useCallback(
		(onStoreChange: () => void) => {
			const subscription = navigator.addLifecycleListener(onStoreChange);
			return () => {
				subscription.remove();
			};
		},
		[navigator],
	);
	const getSnapshot = useCallback(
		() => selector(navigator.lifecycleState),
		[navigator, selector],
	);
	return useSyncExternalStore(subscribe, getSnapshot, getSnapshot);
}

export function useSceneState(): SceneLifecycleState {
	return useSceneLifecycleStore(selectSceneState);
}

export function useSceneVisible(): boolean {
	return useSceneLifecycleStore(selectSceneVisible);
}

export function useSceneExitHandler(handler: SceneExitHandler | null | undefined) {
	const navigator = useNavigator();
	const enabled = Boolean(handler);
	const getExitTimeoutMs = useEffectEvent(() => handler?.exitTimeoutMs);
	const onExit = useEffectEvent(() => handler?.onExit());
	const onRestore = useEffectEvent((reason: SceneExitRestoreReason) => {
		handler?.onRestore?.(reason);
	});

	useLayoutEffect(() => {
		if (!enabled) {
			return;
		}
		return registerExitHandler(navigator.sceneId, {
			onExit: () => onExit(),
			onRestore: reason => onRestore(reason),
			get exitTimeoutMs() {
				return getExitTimeoutMs();
			},
		});
	}, [enabled, navigator.sceneId]);
}

export function useBeforeRemove(
	enabled: boolean,
	onBeforeRemove: BeforeRemoveListener,
	options?: BeforeRemoveOptions,
) {
	const navigator = useNavigator();
	const eventCallback = useEffectEvent(onBeforeRemove);
	const actionsKey = options?.actions?.join(',');

	useEffect(() => {
		if (!enabled) {
			return;
		}
		const actions = actionsKey?.split(',').filter(Boolean) as BeforeRemoveOptions['actions'];
		const subscription = navigator.addBeforeRemoveListener(
			event => eventCallback(event),
			actions ? { actions } : undefined,
		);
		return () => {
			subscription.remove();
		};
	}, [enabled, navigator, actionsKey]);
}

export function useVisibleEffect(callback: VisibleEffectCallback) {
	const navigator = useNavigator();
	const event = useEffectEvent(callback);

	useEffect(() => {
		let active = false;
		let cleanup: ReturnType<VisibleEffectCallback>;
		function runCleanup() {
			const prevCleanup = cleanup;
			cleanup = undefined;
			if (typeof prevCleanup === 'function') {
				prevCleanup();
			}
		}
		function update(state: SceneLifecycleState) {
			const visible = state === 'visible';
			if (active === visible) return;
			active = visible;
			if (visible) {
				cleanup = event();
			} else {
				runCleanup();
			}
		}
		const subscription = navigator.addLifecycleListener(update);
		try {
			update(navigator.lifecycleState);
		} catch (error) {
			subscription.remove();
			throw error;
		}
		return () => {
			subscription.remove();
			runCleanup();
		};
	}, [navigator]);
}
