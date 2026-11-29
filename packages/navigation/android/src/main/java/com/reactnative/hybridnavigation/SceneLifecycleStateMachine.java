package com.reactnative.hybridnavigation;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

public class SceneLifecycleStateMachine {

	public interface Listener {
		void onStateChanged(@NonNull SceneLifecycleState prevState, @NonNull SceneLifecycleState newState);
	}

	@Nullable
	private final Listener listener;
	private SceneLifecycleState state = SceneLifecycleState.CREATED;
	private boolean mounted = false;
	private boolean firstRendered = false;
	private boolean hostResumed = false;

	public SceneLifecycleStateMachine(@Nullable Listener listener) {
		this.listener = listener;
	}

	@NonNull
	public SceneLifecycleState getState() {
		return state;
	}

	public boolean isMounted() {
		return mounted;
	}

	public boolean isFirstRendered() {
		return firstRendered;
	}

	public boolean isVisible() {
		return state == SceneLifecycleState.VISIBLE;
	}

	public void onMount() {
		if (state == SceneLifecycleState.DESTROYED) {
			return;
		}
		mounted = true;
		firstRendered = false;
	}

	public void onFirstRenderComplete(boolean canEmitVisible) {
		if (state == SceneLifecycleState.DESTROYED || !mounted || firstRendered) {
			return;
		}
		firstRendered = true;
		if (hostResumed && canEmitVisible) {
			transitionTo(SceneLifecycleState.VISIBLE);
		}
	}

	public void onHostResume(boolean canEmitVisible) {
		if (state == SceneLifecycleState.DESTROYED) {
			return;
		}
		hostResumed = true;
		if (mounted && firstRendered && canEmitVisible) {
			transitionTo(SceneLifecycleState.VISIBLE);
		}
	}

	public void onHostPause(boolean shouldEmitInvisible) {
		if (state == SceneLifecycleState.DESTROYED) {
			return;
		}
		hostResumed = false;
		if (shouldEmitInvisible && state == SceneLifecycleState.VISIBLE) {
			transitionTo(SceneLifecycleState.INVISIBLE);
		}
	}

	public void onUnmount() {
		if (state == SceneLifecycleState.DESTROYED) {
			return;
		}
		if (state == SceneLifecycleState.VISIBLE) {
			transitionTo(SceneLifecycleState.INVISIBLE);
		}
		mounted = false;
		firstRendered = false;
	}

	public void onReload() {
		onUnmount();
	}

	public void onDestroy() {
		if (state == SceneLifecycleState.DESTROYED) {
			return;
		}
		if (state == SceneLifecycleState.VISIBLE) {
			transitionTo(SceneLifecycleState.INVISIBLE);
		}
		mounted = false;
		firstRendered = false;
		hostResumed = false;
		transitionTo(SceneLifecycleState.DESTROYED);
	}

	private void transitionTo(@NonNull SceneLifecycleState nextState) {
		if (state == nextState) {
			return;
		}
		SceneLifecycleState prevState = state;
		state = nextState;
		if (listener != null) {
			listener.onStateChanged(prevState, nextState);
		}
	}
}
