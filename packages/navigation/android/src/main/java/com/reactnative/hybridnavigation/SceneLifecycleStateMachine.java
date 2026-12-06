package com.reactnative.hybridnavigation;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

public class SceneLifecycleStateMachine {

	public interface Listener {
		void onStateChanged(@NonNull SceneLifecycleState prevState, @NonNull SceneLifecycleState newState);
	}

	public interface ReadyForVisibleCheck {
		boolean isReadyForVisible();
	}

	@Nullable
	private final Listener listener;
	@Nullable
	private final ReadyForVisibleCheck readyForVisibleCheck;
	private final Handler mainHandler = new Handler(Looper.getMainLooper());
	private SceneLifecycleState state = SceneLifecycleState.CREATED;
	private boolean mounted = false;
	private boolean firstRendered = false;
	private boolean hostResumed = false;
	private boolean visibleScheduled = false;
	private int generation = 0;
	@Nullable
	private Runnable pendingVisibleRunnable;

	public SceneLifecycleStateMachine(@Nullable Listener listener) {
		this(listener, null);
	}

	public SceneLifecycleStateMachine(@Nullable Listener listener, @Nullable ReadyForVisibleCheck readyForVisibleCheck) {
		this.listener = listener;
		this.readyForVisibleCheck = readyForVisibleCheck;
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

	public boolean isVisibleScheduled() {
		return visibleScheduled;
	}

	public void onMount() {
		if (state == SceneLifecycleState.DESTROYED) {
			return;
		}
		cancelScheduledVisible();
		mounted = true;
		firstRendered = false;
	}

	public void onFirstRenderComplete(boolean canEmitVisible) {
		if (state == SceneLifecycleState.DESTROYED || !mounted || firstRendered) {
			return;
		}
		firstRendered = true;
		scheduleVisibleIfReady(canEmitVisible);
	}

	public void onHostResume(boolean canEmitVisible) {
		if (state == SceneLifecycleState.DESTROYED) {
			return;
		}
		hostResumed = true;
		scheduleVisibleIfReady(canEmitVisible);
	}

	public void onHostPause(boolean shouldEmitInvisible) {
		if (state == SceneLifecycleState.DESTROYED) {
			return;
		}
		cancelScheduledVisible();
		hostResumed = false;
		if (shouldEmitInvisible && state == SceneLifecycleState.VISIBLE) {
			transitionTo(SceneLifecycleState.INVISIBLE);
		}
	}

	public void onUnmount() {
		if (state == SceneLifecycleState.DESTROYED) {
			return;
		}
		cancelScheduledVisible();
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
		cancelScheduledVisible();
		if (state == SceneLifecycleState.VISIBLE) {
			transitionTo(SceneLifecycleState.INVISIBLE);
		}
		mounted = false;
		firstRendered = false;
		hostResumed = false;
		transitionTo(SceneLifecycleState.DESTROYED);
	}

	private void scheduleVisibleIfReady(boolean canEmitVisible) {
		if (state == SceneLifecycleState.DESTROYED
			|| !mounted
			|| !firstRendered
			|| !hostResumed
			|| !canEmitVisible
			|| state == SceneLifecycleState.VISIBLE
			|| visibleScheduled) {
			return;
		}
		visibleScheduled = true;
		final int scheduledGeneration = ++generation;
		Runnable runnable = () -> {
			if (scheduledGeneration != generation) {
				return;
			}
			visibleScheduled = false;
			pendingVisibleRunnable = null;
			if (state == SceneLifecycleState.DESTROYED
				|| state == SceneLifecycleState.VISIBLE
				|| !mounted
				|| !firstRendered
				|| !hostResumed) {
				return;
			}
			if (readyForVisibleCheck != null && !readyForVisibleCheck.isReadyForVisible()) {
				return;
			}
			transitionTo(SceneLifecycleState.VISIBLE);
		};
		pendingVisibleRunnable = runnable;
		mainHandler.post(runnable);
	}

	private void cancelScheduledVisible() {
		generation++;
		visibleScheduled = false;
		if (pendingVisibleRunnable != null) {
			mainHandler.removeCallbacks(pendingVisibleRunnable);
			pendingVisibleRunnable = null;
		}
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
