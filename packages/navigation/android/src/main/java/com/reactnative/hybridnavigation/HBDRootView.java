package com.reactnative.hybridnavigation;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Bundle;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.facebook.react.interfaces.TaskInterface;
import com.facebook.react.interfaces.fabric.ReactSurface;
import com.facebook.react.runtime.ReactSurfaceImpl;
import com.facebook.react.runtime.ReactSurfaceView;

@SuppressLint("ClickableViewAccessibility")
public class HBDRootView extends FrameLayout {

	@Nullable
	private ReactSurface surface;

	@Nullable
	private ReactSurfaceView reactSurfaceView;

	@Nullable
	private TaskInterface<Void> startTask;

	@Nullable
	private Bundle appProperties;

	public HBDRootView(@NonNull Context context) {
		super(context);
	}

	public HBDRootView(@NonNull Context context, @Nullable AttributeSet attrs) {
		super(context, attrs);
	}

	public HBDRootView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
		super(context, attrs, defStyleAttr);
	}

	public void setSurface(@NonNull ReactSurface reactSurface) {
		attachSurfaceInternal(reactSurface, null, true);
	}

	public void attachPrewarmedSurface(@NonNull ReactSurface reactSurface, @Nullable TaskInterface<Void> existingStartTask) {
		attachSurfaceInternal(reactSurface, existingStartTask, false);
	}

	private void attachSurfaceInternal(
		@NonNull ReactSurface reactSurface,
		@Nullable TaskInterface<Void> existingStartTask,
		boolean shouldStart
	) {
		if (surface == reactSurface) {
			return;
		}

		clearSurface();
		surface = reactSurface;

		View view = reactSurface.getView();
		if (view == null) {
			throw new IllegalStateException("[Navigation] ReactSurface.getView() 不能为空。");
		}
		if (view.getParent() instanceof ViewGroup oldParent && oldParent != this) {
			oldParent.removeView(view);
		}

		addView(view, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
		reactSurfaceView = findReactSurfaceView(this);

		// Prevent double-dispatch of ACTION_DOWN to JSTouchDispatcher.
		// ReactRootView dispatches touch events to JS in both onInterceptTouchEvent and onTouchEvent.
		// When no Fabric child view handles the DOWN (e.g. during initial render), onTouchEvent is
		// also called, causing JSTouchDispatcher to receive a duplicate DOWN before UP/CANCEL.
		// Returning true from the listener for ACTION_DOWN prevents onTouchEvent from firing,
		// while still allowing MOVE/UP/CANCEL to reach onTouchEvent normally.
		if (reactSurfaceView != null) {
			reactSurfaceView.setOnTouchListener((v, event) -> {
				int action = event.getAction() & MotionEvent.ACTION_MASK;
				return action == MotionEvent.ACTION_DOWN;
			});
		}

		if (shouldStart && appProperties != null) {
			applyAppProperties(appProperties);
		}

		startTask = shouldStart ? reactSurface.start() : existingStartTask;
	}

	public void clearSurface() {
		clearSurface(true);
	}

	public void clearSurface(boolean stopSurface) {
		ReactSurface oldSurface = surface;
		ReactSurfaceView oldReactSurfaceView = reactSurfaceView;
		TaskInterface<Void> oldStartTask = startTask;
		View oldSurfaceRootView = oldReactSurfaceView;

		if (oldSurfaceRootView == null && oldSurface != null) {
			oldSurfaceRootView = oldSurface.getView();
		}

		surface = null;
		reactSurfaceView = null;
		startTask = null;

		if (oldReactSurfaceView != null) {
			oldReactSurfaceView.setOnTouchListener(null);
		}

		View surfaceRootView = oldSurfaceRootView;
		if (oldSurface != null && stopSurface) {
			ReactSurfaceCleanup.stopThenRun(oldSurface, oldStartTask, () -> removeSurfaceRootView(surfaceRootView));
			return;
		}

		removeSurfaceRootView(surfaceRootView);
	}

	public void setAppProperties(@Nullable Bundle appProperties) {
		this.appProperties = appProperties == null ? null : new Bundle(appProperties);
		applyAppProperties(this.appProperties);
	}

	@Nullable
	private ReactSurfaceView findReactSurfaceView(@NonNull ViewGroup parent) {
		for (int i = 0; i < parent.getChildCount(); i++) {
			View child = parent.getChildAt(i);
			if (child instanceof ReactSurfaceView surfaceView) {
				return surfaceView;
			}

			if (child instanceof ViewGroup childGroup) {
				ReactSurfaceView result = findReactSurfaceView(childGroup);
				if (result != null) {
					return result;
				}
			}
		}

		return null;
	}

	private void applyAppProperties(@Nullable Bundle appProperties) {
		if (appProperties == null || surface == null) {
			return;
		}

		if (surface instanceof ReactSurfaceImpl surfaceImpl) {
			surfaceImpl.updateInitProps(new Bundle(appProperties));
		}
	}

	private void removeSurfaceRootView(@Nullable View oldSurfaceRootView) {
		if (oldSurfaceRootView == null) {
			return;
		}

		if (oldSurfaceRootView.getParent() == this) {
			removeView(oldSurfaceRootView);
		}
	}
}
