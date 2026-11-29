package com.reactnative.hybridnavigation;

import android.annotation.SuppressLint;
import android.content.pm.ActivityInfo;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentActivity;

import com.navigation.androidx.AwesomeFragment;
import com.navigation.androidx.FragmentHelper;
import com.navigation.androidx.PresentableActivity;
import com.navigation.androidx.PresentationStyle;

import java.util.HashSet;
import java.util.Set;

public class OrientationCoordinator {

	private final FragmentActivity activity;
	private final ReactManager reactManager;
	@Nullable
	private ScreenOrientation currentOrientation;

	public OrientationCoordinator(@NonNull FragmentActivity activity, @NonNull ReactManager reactManager) {
		this.activity = activity;
		this.reactManager = reactManager;
	}

	private boolean isActivityUnavailable() {
		return activity.isFinishing() || activity.isDestroyed();
	}

	@NonNull
	public ScreenOrientation resolveOrientation(@NonNull HybridFragment fragment) {
		return resolveOrientation(fragment, new HashSet<>());
	}

	@NonNull
	private ScreenOrientation resolveOrientation(@NonNull HybridFragment fragment, @NonNull Set<AwesomeFragment> visited) {
		if (!visited.add(fragment)) {
			return reactManager.getGlobalStyle().getDefaultOrientation();
		}

		ScreenOrientation explicit = fragment.getExplicitOrientation();
		if (explicit != null) {
			return explicit;
		}

		AwesomeFragment modalContainer = findModalContainer(fragment);
		if (modalContainer != null) {
			ScreenOrientation inherited = resolveModalInheritedOrientation(fragment, modalContainer, visited);
			if (inherited != null) {
				return inherited;
			}
			if (currentOrientation != null) {
				return currentOrientation;
			}
		}

		return reactManager.getGlobalStyle().getDefaultOrientation();
	}

	public boolean requiresOrientationChange(@NonNull HybridFragment fragment) {
		ScreenOrientation target = resolveOrientation(fragment);
		ScreenOrientation active = currentOrientation != null ? currentOrientation : reactManager.getGlobalStyle().getDefaultOrientation();
		return target != active;
	}

	@SuppressLint("SourceLockedOrientationActivity")
	public void applyForScene(@NonNull HybridFragment fragment) {
		if (isActivityUnavailable() || !fragment.isAdded() || fragment.isResumingForRedirect()) {
			return;
		}

		ScreenOrientation target = resolveOrientation(fragment);
		applyOrientation(target, fragment.getView());
	}

	public void onSceneOptionsUpdated(@NonNull HybridFragment fragment) {
		if (isActivityUnavailable() || !fragment.isAdded()) {
			return;
		}
		if (!fragment.isResumed() || fragment.isResumingForRedirect()) {
			return;
		}
		applyForScene(fragment);
	}

	@SuppressLint("SourceLockedOrientationActivity")
	private void applyOrientation(@NonNull ScreenOrientation target, @Nullable View sceneView) {
		int requested = activity.getRequestedOrientation();
		int desired = target.getActivityInfoOrientation();
		currentOrientation = target;

		if (target == ScreenOrientation.LANDSCAPE && isRequestedOrientationLandscape(requested)) {
			return;
		}

		if (requested == desired) {
			return;
		}

		if (target == ScreenOrientation.PORTRAIT && isRequestedOrientationLandscape(requested) && sceneView != null) {
			sceneView.clearAnimation();
		}

		activity.setRequestedOrientation(desired);
	}

	@Nullable
	private AwesomeFragment findModalContainer(@NonNull AwesomeFragment fragment) {
		AwesomeFragment current = fragment;
		while (current != null) {
			if (current.getPresentationStyle() == PresentationStyle.OverFullScreen) {
				return current;
			}
			current = current.getParentAwesomeFragment();
		}
		return null;
	}

	@Nullable
	private ScreenOrientation resolveModalInheritedOrientation(@NonNull HybridFragment modalFragment, @NonNull AwesomeFragment modalContainer, @NonNull Set<AwesomeFragment> visited) {
		String presentingSceneId = modalFragment.getPresentingSceneId();
		if (presentingSceneId == null && modalContainer != modalFragment) {
			presentingSceneId = FragmentHelper.getArguments(modalContainer).getString(PresentableActivity.ARG_PRESENTING_SCENE_ID);
		}
		if (presentingSceneId != null) {
			AwesomeFragment presenting = FragmentHelper.findAwesomeFragment(activity.getSupportFragmentManager(), presentingSceneId);
			if (presenting instanceof HybridFragment hybridPresenting && hybridPresenting != modalFragment && !visited.contains(hybridPresenting)) {
				return resolveOrientation(hybridPresenting, visited);
			}
			if (presenting != null && presenting != modalFragment && presenting != modalContainer) {
				HybridFragment primary = reactManager.primaryFragment(presenting);
				if (primary != null && primary != modalFragment && !visited.contains(primary)) {
					return resolveOrientation(primary, visited);
				}
			}
		}

		AwesomeFragment presenting = modalContainer.getPresentingFragment();
		if (presenting != null && presenting != modalFragment && presenting != modalContainer) {
			HybridFragment primary = reactManager.primaryFragment(presenting);
			if (primary != null && primary != modalFragment && !visited.contains(primary)) {
				return resolveOrientation(primary, visited);
			}
			if (presenting instanceof HybridFragment hybridPresenting && !visited.contains(hybridPresenting)) {
				return resolveOrientation(hybridPresenting, visited);
			}
		}
		return null;
	}

	private boolean isRequestedOrientationLandscape(int requestedOrientation) {
		return requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
			|| requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
			|| requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
			|| requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE;
	}
}
