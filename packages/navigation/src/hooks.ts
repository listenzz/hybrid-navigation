import { useContext, useEffect, useEffectEvent, useLayoutEffect, useState } from 'react';
import { registerExitHandler } from './handler/SceneExitHandler';
import Navigation from './Navigation';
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

export function useSceneState(): SceneLifecycleState {
	const navigator = useNavigator();
	const [state, setState] = useState<SceneLifecycleState>(() =>
		Navigation.getSceneState(navigator.sceneId),
	);

	useEffect(() => {
		setState(Navigation.getSceneState(navigator.sceneId));
		const subscription = Navigation.addLifecycleListener(navigator.sceneId, nextState => {
			setState(nextState);
		});
		return () => {
			subscription.remove();
		};
	}, [navigator.sceneId]);

	return state;
}

export function useSceneVisible(): boolean {
	const navigator = useNavigator();
	const [visible, setVisible] = useState<boolean>(
		() => Navigation.getSceneState(navigator.sceneId) === 'visible',
	);

	useEffect(() => {
		setVisible(Navigation.getSceneState(navigator.sceneId) === 'visible');
		const subscription = Navigation.addLifecycleListener(navigator.sceneId, nextState => {
			setVisible(nextState === 'visible');
		});
		return () => {
			subscription.remove();
		};
	}, [navigator.sceneId]);

	return visible;
}

export function useSceneExitHandler(handler: SceneExitHandler | null | undefined) {
	const navigator = useNavigator();
	const enabled = Boolean(handler);
	const exitTimeoutMs = handler?.exitTimeoutMs;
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
			...(exitTimeoutMs !== undefined ? { exitTimeoutMs } : {}),
		});
	}, [enabled, exitTimeoutMs, navigator.sceneId]);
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
		const subscription = Navigation.addBeforeRemoveListener(
			navigator.sceneId,
			event => eventCallback(event),
			actions ? { actions } : undefined,
		);
		return () => {
			subscription.remove();
		};
	}, [enabled, navigator.sceneId, actionsKey]);
}

export function useVisibleEffect(callback: VisibleEffectCallback) {
	const navigator = useNavigator();
	const event = useEffectEvent(callback);

	useEffect(() => {
		let active = false;
		let cleanup: ReturnType<VisibleEffectCallback>;
		function update(state: SceneLifecycleState) {
			const visible = state === 'visible';
			if (active === visible) return;
			active = visible;
			if (visible) {
				cleanup = event();
			} else {
				if (typeof cleanup === 'function') cleanup();
				cleanup = undefined;
			}
		}
		const subscription = Navigation.addLifecycleListener(navigator.sceneId, update);
		update(navigator.lifecycleState);
		return () => {
			subscription.remove();
			if (typeof cleanup === 'function') cleanup();
		};
	}, [navigator]);
}
