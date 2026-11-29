import { useContext, useEffect, useEffectEvent, useState } from 'react';
import Navigation from './Navigation';
import { Navigator, NavigationContext } from './Navigator';
import type { RouteName, SceneLifecycleState } from './Route';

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

export function useVisibleEffect(callback: VisibleEffectCallback) {
	const navigator = useNavigator();
	const event = useEffectEvent(callback);

	useEffect(() => {
		let destructor: (() => void) | void;
		if (navigator.visibility === 'visible') {
			destructor = event();
		}
		const subscription = Navigation.addVisibilityEventListener(navigator.sceneId, v => {
			if (v === 'visible') {
				destructor = event();
			} else {
				if (typeof destructor === 'function') {
					destructor();
				}
				destructor = undefined;
			}
		});
		return () => {
			subscription.remove();
			if (typeof destructor === 'function') {
				destructor();
			}
		};
	}, [navigator]);
}
