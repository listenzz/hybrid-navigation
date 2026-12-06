package com.reactnative.hybridnavigation;

import android.graphics.Rect;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.FragmentActivity;

import com.facebook.common.logging.FLog;
import com.facebook.react.ReactHost;
import com.facebook.react.bridge.Arguments;
import com.facebook.react.interfaces.fabric.ReactSurface;
import com.facebook.react.uimanager.PixelUtil;
import com.navigation.androidx.AwesomeFragment;
import com.navigation.androidx.DrawerFragment;
import com.navigation.androidx.SystemUI;

public class ReactFragment extends HybridFragment implements ReactManager.ReactBridgeReloadListener {

	protected static final String TAG = "Navigation";

	private HBDRootView reactRootView;

	private ReactSurface reactSurface;

	@Nullable
	private ReactManager.ReactModuleRegisterListener pendingRegisterListener;

	@Override
	protected boolean isNativeManagedLifecycle() {
		return false;
	}

	@Nullable
	@Override
	public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
		View view = inflater.inflate(R.layout.nav_fragment_react, container, false);
		reactRootView = view.findViewById(R.id.react_content);
		if (isReactModuleRegisterCompleted()) {
			mountReactView(container);
		} else {
			scheduleMountWhenRegistered(container);
		}
		return view;
	}

	private void scheduleMountWhenRegistered(@Nullable ViewGroup container) {
		clearPendingRegisterListener();
		pendingRegisterListener = new ReactManager.ReactModuleRegisterListener() {
			@Override
			public void onReactModuleRegisterCompleted() {
				clearPendingRegisterListener();
				if (reactRootView == null || reactSurface != null || !isAdded()) {
					return;
				}
				mountReactView(container);
				if (isResumed() && !isResumingForRedirect()) {
					getLifecycleStateMachine().onHostResume(canEmitReactVisibility());
				}
			}
		};
		getReactManager().addReactModuleRegisterListener(pendingRegisterListener);
	}

	private void clearPendingRegisterListener() {
		if (pendingRegisterListener != null) {
			getReactManager().removeReactModuleRegisterListener(pendingRegisterListener);
			pendingRegisterListener = null;
		}
	}

	@Override
	public void onDestroyView() {
		super.onDestroyView();
		clearPendingRegisterListener();
		unmountReactView();
		reactRootView = null;
	}

	@Override
	public void onResume() {
		super.onResume();
		if (isResumingForRedirect()) {
			return;
		}
		getLifecycleStateMachine().onHostResume(canEmitReactVisibility());
	}

	@Override
	void syncPausedVisibilityOnReactContextResumed() {
		if ((isResumed() && !isResumingForRedirect())
			|| (!getLifecycleStateMachine().isVisible() && !getLifecycleStateMachine().isVisibleScheduled())) {
			return;
		}
		getLifecycleStateMachine().onHostPause(canEmitReactVisibility());
	}

	@Override
	void syncVisibilityOnReactContextResumed() {
		if (!isResumed() || isResumingForRedirect()) {
			return;
		}
		getLifecycleStateMachine().onHostResume(canEmitReactVisibility());
	}

	@Override
	public void onPause() {
		super.onPause();
		getLifecycleStateMachine().onHostPause(canEmitReactVisibility());
	}

	private boolean canEmitReactVisibility() {
		return reactSurface != null && isReactModuleRegisterCompleted() && isReactContextResumed();
	}

	@Override
	protected boolean isReadyForVisible() {
		return isAdded() && isResumed() && !isResumingForRedirect() && canEmitReactVisibility();
	}

	@Override
	public void onReload() {
		getLifecycleStateMachine().onReload();
		unmountReactView(true);
	}

	private void mountReactView(@Nullable ViewGroup container) {
		initReactRootView(container);
		getReactManager().addReactBridgeReloadListener(this);
		getLifecycleStateMachine().onMount();
	}

	private void unmountReactView() {
		unmountReactView(false);
	}

	private void unmountReactView(boolean detachImmediately) {
		getReactManager().removeReactBridgeReloadListener(this);
		getLifecycleStateMachine().onUnmount();

		if (reactSurface != null) {
			FLog.w(TAG, "销毁页面-：" + getModuleName());
			reactSurface = null;
		}

		if (reactRootView != null) {
			reactRootView.clearSurface(true, detachImmediately);
		}
	}

	public void signalFirstRenderComplete() {
		boolean canEmit = canEmitReactVisibility() && isResumed() && !isResumingForRedirect();
		getLifecycleStateMachine().onFirstRenderComplete(canEmit);
	}

	public boolean isFirstRenderCompleted() {
		return getLifecycleStateMachine().isFirstRendered();
	}

	@Override
	public void onFragmentResult(int requestCode, int resultCode, Bundle data) {
		super.onFragmentResult(requestCode, resultCode, data);
		Bundle result = new Bundle();
		result.putInt("requestCode", requestCode);
		result.putInt("resultCode", resultCode);
		result.putBundle("resultData", data);
		result.putString("sceneId", getSceneId());
		NativeEvent nativeEvent = NativeEvent.getInstance();
		if (nativeEvent != null) {
			nativeEvent.emitOnResult(Arguments.fromBundle(result));
		}
	}

	private void initReactRootView(@Nullable ViewGroup container) {
		HBDRootView rootView = reactRootView;
		if (rootView == null) {
			throw new IllegalStateException("[Navigation] HBDRootView 还没有创建。");
		}
		ReactHost reactHost = getReactManager().getReactHost();
		Bundle initialProps = buildInitialProps(requireActivity(), this, container);
		ReactSurface reactSurface = reactHost.createSurface(requireContext(), getModuleName(), initialProps);
		this.reactSurface = reactSurface;

		rootView.setAppProperties(initialProps);
		rootView.setSurface(reactSurface);
	}

	@NonNull
	private Bundle buildInitialProps(@NonNull FragmentActivity activity, @NonNull AwesomeFragment host, @Nullable View container) {
		Bundle props = getProps();
		if (!getReactManager().getGlobalStyle().isInjectInitialMetrics() || props.containsKey("initialMetrics")
			|| container == null || host.getTabBarFragment() != null || isFragmentInsideDrawerMenu(host)) {
			return props;
		}

		Window window = activity.getWindow();
		View decor = window.getDecorView();
		View content = decor.findViewById(android.R.id.content);
		if (content == null || container.getRootView() != decor || container.getWidth() <= 0 || container.getHeight() <= 0
			|| container.getWidth() != content.getWidth() || container.getHeight() != content.getHeight()
			|| !canUseCurrentWindowGeometry(window, content.getWidth(), content.getHeight())) {
			return props;
		}

		Rect frame = new Rect();
		Rect contentFrame = new Rect();
		WindowInsetsCompat windowInsets = ViewCompat.getRootWindowInsets(decor);
		if (windowInsets == null || !container.getGlobalVisibleRect(frame) || !content.getGlobalVisibleRect(contentFrame)
			|| !frame.equals(contentFrame) || frame.width() != container.getWidth() || frame.height() != container.getHeight()) {
			return props;
		}

		Insets system = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
		Bundle insets = new Bundle();
		insets.putDouble("top", PixelUtil.toDIPFromPixel(Math.max(0, system.top - frame.top)));
		insets.putDouble("right", PixelUtil.toDIPFromPixel(Math.max(0, system.right - (decor.getWidth() - frame.right))));
		insets.putDouble("bottom", PixelUtil.toDIPFromPixel(Math.max(0, system.bottom - (decor.getHeight() - frame.bottom))));
		insets.putDouble("left", PixelUtil.toDIPFromPixel(Math.max(0, system.left - frame.left)));

		Bundle bounds = new Bundle();
		bounds.putDouble("x", PixelUtil.toDIPFromPixel(frame.left));
		bounds.putDouble("y", PixelUtil.toDIPFromPixel(frame.top));
		bounds.putDouble("width", PixelUtil.toDIPFromPixel(frame.width()));
		bounds.putDouble("height", PixelUtil.toDIPFromPixel(frame.height()));

		Bundle metrics = new Bundle();
		metrics.putBundle("insets", insets);
		metrics.putBundle("frame", bounds);
		Bundle initialProps = new Bundle(props);
		initialProps.putBundle("initialMetrics", metrics);
		return initialProps;
	}

	private boolean canUseCurrentWindowGeometry(@NonNull Window window, int width, int height) {
		if (!window.getDecorView().isAttachedToWindow()) {
			return false;
		}
		OrientationCoordinator coordinator = getOrientationCoordinator();
		if (coordinator != null && coordinator.requiresOrientationChange(this)) {
			return false;
		}
		ScreenOrientation targetOrientation = coordinator != null
			? coordinator.resolveOrientation(this)
			: getReactManager().getGlobalStyle().getDefaultOrientation();
		boolean windowIsLandscape = width > height;
		if (targetOrientation == ScreenOrientation.LANDSCAPE && !windowIsLandscape) {
			return false;
		}
		if (targetOrientation == ScreenOrientation.PORTRAIT && windowIsLandscape) {
			return false;
		}
		if (SystemUI.isStatusBarHidden(window) != resolvePreferredStatusBarHidden()) {
			return false;
		}
		if (SystemUI.isNavigationBarHidden(window) != resolvePreferredNavigationBarHidden()) {
			return false;
		}
		return true;
	}

	private boolean resolvePreferredStatusBarHidden() {
		if (isAdded()) {
			return preferredStatusBarHidden();
		}
		Bundle options = getOptions();
		if (options.get("statusBarHidden") != null) {
			return options.getBoolean("statusBarHidden");
		}
		return false;
	}

	private boolean resolvePreferredNavigationBarHidden() {
		if (isAdded()) {
			return preferredNavigationBarHidden();
		}
		Bundle options = getOptions();
		if (options.get("navigationBarHiddenAndroid") != null) {
			return options.getBoolean("navigationBarHiddenAndroid");
		}
		return false;
	}

	private boolean isFragmentInsideDrawerMenu(@NonNull AwesomeFragment fragment) {
		DrawerFragment drawer = fragment.getDrawerFragment();
		if (drawer == null) {
			return false;
		}
		AwesomeFragment menu = drawer.getMenuFragment();
		if (menu == null) {
			return false;
		}
		AwesomeFragment current = fragment;
		while (current != null) {
			if (current == menu) {
				return true;
			}
			current = current.getParentAwesomeFragment();
		}
		return false;
	}

	@Override
	public void setAppProperties(@NonNull Bundle props) {
		super.setAppProperties(props);
		if (isReactModuleRegisterCompleted() && reactRootView != null) {
			reactRootView.setAppProperties(getProps());
		}
	}

	@Override
	public String getDebugTag() {
		return "[" + getModuleName() + "]";
	}

}
