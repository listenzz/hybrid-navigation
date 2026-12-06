package com.reactnative.hybridnavigation;

import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.KeyEvent;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.facebook.common.logging.FLog;
import com.facebook.react.bridge.ReactContext;
import com.facebook.react.bridge.ReadableMap;
import com.facebook.react.modules.core.DefaultHardwareBackBtnHandler;
import com.facebook.react.modules.core.PermissionAwareActivity;
import com.facebook.react.modules.core.PermissionListener;
import com.navigation.androidx.AwesomeActivity;
import com.navigation.androidx.AwesomeFragment;
import com.navigation.androidx.Style;
import com.navigation.androidx.TransitionAnimation;
import com.reactnative.hybridnavigation.navigator.ScreenNavigator;

public class ReactAppCompatActivity extends AwesomeActivity implements DefaultHardwareBackBtnHandler, PermissionAwareActivity, ReactManager.ReactModuleRegisterListener {

	protected static final String TAG = "Navigation";

	private final ReactAppCompatActivityDelegate mDelegate;
	private final OrientationCoordinator mOrientationCoordinator;
	private boolean mResumed = false;

	private final OnBackPressedCallback mBackPressedCallback =
		new OnBackPressedCallback(true) {
			@Override
			public void handleOnBackPressed() {
				if (!mDelegate.onBackPressed()) {
					performNavigationBackPressed();
				}
				updateBackPressedCallbackState();
			}
		};

	protected ReactAppCompatActivity() {
		mDelegate = createReactActivityDelegate();
		mOrientationCoordinator = new OrientationCoordinator(this, ReactManager.get());
	}

	@NonNull
	public OrientationCoordinator getOrientationCoordinator() {
		return mOrientationCoordinator;
	}

	protected ReactAppCompatActivityDelegate createReactActivityDelegate() {
		return new ReactAppCompatActivityDelegate(this, ReactManager.get());
	}

	public boolean isFinishingOrDestroyed() {
		return isFinishing() || isDestroyed();
	}

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		mDelegate.onCreate(savedInstanceState);
		getOnBackPressedDispatcher().addCallback(this, mBackPressedCallback);
		updateBackPressedCallbackState();

		ReactManager reactManager = getReactManager();
		reactManager.attachActivity(this);
		reactManager.addReactModuleRegisterListener(this);
		if (reactManager.isReactModuleRegisterCompleted()) {
			onReactModuleRegisterCompleted();
		}
	}

	@Override
	protected void onCustomStyle(@NonNull Style style) {
		super.onCustomStyle(style);
		getReactManager().getGlobalStyle().inflateStyle(this, style);
	}

	public void inflateStyle() {
		Style style = getStyle();
		if (style != null && !isFinishingOrDestroyed()) {
			FLog.i(TAG, "ReactAppCompatActivity#inflateStyle");
			getReactManager().getGlobalStyle().inflateStyle(this, style);
		}
	}

	@Override
	protected void onDestroy() {
		ReactManager reactManager = getReactManager();
		reactManager.removeReactModuleRegisterListener(this);
		reactManager.detachActivity(this);
		super.onDestroy();
		mDelegate.onDestroy();
	}

	@Override
	public void onReactModuleRegisterCompleted() {
		FLog.i(TAG, "ReactAppCompatActivity#onReactModuleRegisterCompleted");
		inflateStyle();

		ReactManager reactManager = getReactManager();
		if (reactManager.hasQueuedSetRoot()) {
			reactManager.drainCommandQueue();
			return;
		}

		Fragment fragment = getSupportFragmentManager().findFragmentById(android.R.id.content);
		if (fragment == null) {
			onCreateMainComponent();
			return;
		}
		if (hasPendingClearFragments()) {
			scheduleTaskAtStarted(() -> {
				if (isFinishingOrDestroyed() || reactManager.hasQueuedSetRoot()) {
					return;
				}
				if (hasPendingClearFragments()) {
					clearFragmentsSync();
				}
				if (getSupportFragmentManager().findFragmentById(android.R.id.content) == null) {
					onCreateMainComponent();
				}
			});
			return;
		}

		scheduleTaskAtStarted(() -> {
			if (isFinishingOrDestroyed() || reactManager.hasQueuedSetRoot()) {
				return;
			}
			Fragment restored = getSupportFragmentManager().findFragmentById(android.R.id.content);
			if (restored != null) {
				updateBackPressedCallbackState();
				reactManager.setViewHierarchyReady(true);
			}
		});
	}

	protected void setNeedsSystemBarsAppearanceUpdate() {
		Fragment fragment = getSupportFragmentManager().findFragmentById(android.R.id.content);
		if (fragment instanceof AwesomeFragment awesomeFragment) {
			awesomeFragment.setNeedsLayoutInDisplayCutoutModeUpdate();
			awesomeFragment.setNeedsStatusBarAppearanceUpdate();
			awesomeFragment.setNeedsNavigationBarAppearanceUpdate();
		}
	}

	protected void onCreateMainComponent() {
		ReactManager reactManager = getReactManager();
		ReactContext reactContext = reactManager.getCurrentReactContext();
		if (mResumed && reactContext != null && reactContext.getCurrentActivity() == null) {
			mDelegate.onResume();
		}

		String mainComponentName = getMainComponentName();
		if (mainComponentName != null) {
			AwesomeFragment fragment = reactManager.createFragment(mainComponentName);
			ReactStackFragment stackFragment = new ReactStackFragment();
			stackFragment.setRootFragment(fragment);
			setActivityRootFragment(stackFragment);
			return;
		}

		if (reactManager.hasQueuedSetRoot()) {
			reactManager.drainCommandQueue();
			return;
		}

		ReadableMap stickyLayout = reactManager.getStickyLayout();
		if (stickyLayout != null) {
			FLog.i(TAG, "Set root Fragment from sticky layout when create main component.");
			setActivityRootFragment(stickyLayout);
			return;
		}

		ReadableMap rootLayout = reactManager.getRootLayout();
		if (rootLayout != null) {
			FLog.i(TAG, "Set root Fragment from last root layout when create main component.");
			setActivityRootFragment(rootLayout);
			return;
		}

		FLog.w(TAG, "No layout to set when create main component.");
	}

	protected String getMainComponentName() {
		return null;
	}

	protected void setActivityRootFragment(ReadableMap layout) {
		ReactManager reactManager = getReactManager();
		ReactContext reactContext = reactManager.getCurrentReactContext();
		if (reactContext == null || !reactContext.hasActiveReactInstance()) {
			FLog.w(TAG, "ReactContext hasn't active ReactInstance, skip action `setActivityRootFragment`.");
			return;
		}

		AwesomeFragment fragment;
		try {
			fragment = reactManager.createFragment(layout);
		} catch (RuntimeException e) {
			FLog.e(TAG, "Failed to create root fragment", e);
			return;
		}
		if (fragment != null) {
			setActivityRootFragment(fragment);
		}
	}

	@NonNull
	@Override
	protected TransitionAnimation resolveDismissAnimation(@NonNull AwesomeFragment dismissedTarget, @Nullable AwesomeFragment revealedTarget) {
		return ScreenNavigator.resolveDismissAnimation(dismissedTarget, revealedTarget);
	}

	@Override
	public void setActivityRootFragment(@NonNull AwesomeFragment fragment) {
		getReactManager().installRootFragment(this, fragment, () -> ReactAppCompatActivity.super.setActivityRootFragment(fragment));
	}

	@Override
	protected void onResume() {
		super.onResume();
		mResumed = true;
		mDelegate.onResume();
		getReactManager().onActivityResumed(this);
	}

	@Override
	protected void onPause() {
		mResumed = false;
		mDelegate.onPause();
		super.onPause();
	}

	@Override
	public void onActivityResult(int requestCode, int resultCode, Intent data) {
		mDelegate.onActivityResult(requestCode, resultCode, data);
		super.onActivityResult(requestCode, resultCode, data);
	}

	@Override
	public boolean onKeyDown(int keyCode, KeyEvent event) {
		return mDelegate.onKeyDown(keyCode, event) || super.onKeyDown(keyCode, event);
	}

	@Override
	public boolean onKeyUp(int keyCode, KeyEvent event) {
		return mDelegate.onKeyUp(keyCode, event) || super.onKeyUp(keyCode, event);
	}

	@Override
	public boolean onKeyLongPress(int keyCode, KeyEvent event) {
		return mDelegate.onKeyLongPress(keyCode, event) || super.onKeyLongPress(keyCode, event);
	}

	@Override
	public void updateBackPressedCallbackState() {
		boolean shouldIntercept = hasNavigationBackTarget() || !isPredictiveBackToHomeEnabled();
		setNavigationBackCallbackEnabled(false);
		mBackPressedCallback.setEnabled(shouldIntercept);
	}

	@Override
	protected void finishWithoutBackIntercept() {
		boolean wasEnabled = mBackPressedCallback.isEnabled();
		mBackPressedCallback.setEnabled(false);
		try {
			super.finishWithoutBackIntercept();
		} finally {
			mBackPressedCallback.setEnabled(wasEnabled);
		}
	}

	@Override
	public void invokeDefaultOnBackPressed() {
		scheduleTaskAtStarted(() -> {
			try {
				performNavigationBackPressed();
			} finally {
				updateBackPressedCallbackState();
			}
		});
	}

	@Override
	public void onNewIntent(Intent intent) {
		if (!mDelegate.onNewIntent(intent)) {
			super.onNewIntent(intent);
		}
	}

	@Override
	protected void onUserLeaveHint() {
		super.onUserLeaveHint();
		mDelegate.onUserLeaveHint();
	}

	@Override
	public void requestPermissions(@NonNull String[] permissions, int requestCode, PermissionListener listener) {
		mDelegate.requestPermissions(permissions, requestCode, listener);
	}

	@Override
	public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
		mDelegate.onRequestPermissionsResult(requestCode, permissions, grantResults);
		super.onRequestPermissionsResult(requestCode, permissions, grantResults);
	}

	public void onWindowFocusChanged(boolean hasFocus) {
		super.onWindowFocusChanged(hasFocus);
		this.mDelegate.onWindowFocusChanged(hasFocus);
	}

	public void onConfigurationChanged(@NonNull Configuration newConfig) {
		super.onConfigurationChanged(newConfig);
		this.mDelegate.onConfigurationChanged(newConfig);
	}

	@NonNull
	protected ReactManager getReactManager() {
		return mDelegate.getReactManager();
	}

	protected final ReactContext getCurrentReactContext() {
		return mDelegate.getCurrentReactContext();
	}

	protected boolean isReactModuleRegisterCompleted() {
		return getReactManager().isReactModuleRegisterCompleted();
	}
}
