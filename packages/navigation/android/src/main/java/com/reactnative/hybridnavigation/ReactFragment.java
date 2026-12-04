package com.reactnative.hybridnavigation;

import android.content.Context;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Choreographer;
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
import com.facebook.react.interfaces.TaskInterface;
import com.facebook.react.interfaces.fabric.ReactSurface;
import com.facebook.react.uimanager.PixelUtil;
import com.navigation.androidx.AwesomeFragment;
import com.navigation.androidx.DrawerFragment;
import com.navigation.androidx.StackFragment;
import com.navigation.androidx.SystemUI;

public class ReactFragment extends HybridFragment implements ReactManager.ReactBridgeReloadListener {

	protected static final String TAG = "Navigation";
	private static final long DEFAULT_PUSH_PREWARM_TIMEOUT_MS = 250L;

	private final Handler mainHandler = new Handler(Looper.getMainLooper());

	private HBDRootView reactRootView;

	private ReactSurface reactSurface;

	@Nullable
	private TaskInterface<Void> prewarmedStartTask;
	private boolean surfacePrewarmed = false;
	@Nullable
	private Runnable pushPrewarmOnReady;
	@Nullable
	private Runnable pushPrewarmTimeoutRunnable;
	private int pushPrewarmGeneration = 0;
	private long pushPrewarmStartUptimeMs = 0L;

	@Nullable
	private ReactManager.ReactModuleRegisterListener pendingRegisterListener;

	@Override
	protected boolean isNativeManagedLifecycle() {
		return false;
	}

	@SuppressWarnings("deprecation")
	private boolean shouldPrewarmPush() {
		Object value = getOptions().get("prewarmPush");
		if (value instanceof Boolean) {
			return (Boolean) value;
		}
		return getReactManager().getGlobalStyle().isPrewarmPush();
	}

	public boolean prepareForAnimatedPush(
		@NonNull StackFragment stackFragment,
		@NonNull View container,
		long timeoutMs,
		@NonNull Runnable onReady
	) {
		if (!shouldPrewarmPush()
			|| !isReactModuleRegisterCompleted()
			|| !shouldAnimatedTransition()
			|| reactSurface != null) {
			return false;
		}
		FragmentActivity activity = stackFragment.getActivity();
		if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
			return false;
		}
		int width = container.getWidth();
		int height = container.getHeight();
		if (width <= 0 || height <= 0) {
			return false;
		}
		Window window = activity.getWindow();
		if (window == null) {
			return false;
		}
		View contentView = window.getDecorView().findViewById(android.R.id.content);
		if (contentView == null || contentView.getWidth() != width || contentView.getHeight() != height) {
			return false;
		}
		if (stackFragment.getTabBarFragment() != null || isFragmentInsideDrawerMenu(stackFragment)) {
			return false;
		}
		if (stackFragment.getPresentingFragment() != null) {
			return false;
		}
		if (!canUseCurrentWindowGeometry(window, width, height)) {
			return false;
		}

		ReactHost reactHost = getReactManager().getReactHost();
		ReactSurface surface = reactHost.createSurface(activity, getModuleName(), buildInitialProps(activity, stackFragment, container));
		View surfaceView = surface.getView();
		if (surfaceView == null) {
			return false;
		}

		// 离屏先按真实容器尺寸测量，让 Fabric 立即使用精确约束执行首帧渲染与挂载，避免右滑前半段空白。
		int widthSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY);
		int heightSpec = View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY);
		surfaceView.measure(widthSpec, heightSpec);
		surfaceView.layout(0, 0, width, height);

		pushPrewarmGeneration += 1;
		int generation = pushPrewarmGeneration;
		pushPrewarmOnReady = onReady;
		pushPrewarmStartUptimeMs = SystemClock.uptimeMillis();
		reactSurface = surface;
		surfacePrewarmed = true;

		getReactManager().registerPrewarmingFragment(this);
		getReactManager().addReactBridgeReloadListener(this);
		getLifecycleStateMachine().onMount();
		prewarmedStartTask = surface.start();

		long safeTimeout = timeoutMs > 0 ? timeoutMs : DEFAULT_PUSH_PREWARM_TIMEOUT_MS;
		Runnable timeoutTask = () -> finishPushPrewarmWait(generation, "timeout");
		pushPrewarmTimeoutRunnable = timeoutTask;
		mainHandler.postDelayed(timeoutTask, safeTimeout);
		return true;
	}

	public void cancelPushPrewarm(boolean stopUnattachedSurface) {
		pushPrewarmGeneration += 1;
		pushPrewarmOnReady = null;
		if (pushPrewarmTimeoutRunnable != null) {
			mainHandler.removeCallbacks(pushPrewarmTimeoutRunnable);
			pushPrewarmTimeoutRunnable = null;
		}
		getReactManager().unregisterPrewarmingFragment(this);
		if (stopUnattachedSurface && surfacePrewarmed && reactRootView == null) {
			surfacePrewarmed = false;
			ReactSurface oldSurface = reactSurface;
			TaskInterface<Void> oldStartTask = prewarmedStartTask;
			reactSurface = null;
			prewarmedStartTask = null;
			getReactManager().removeReactBridgeReloadListener(this);
			getLifecycleStateMachine().onUnmount();
			if (!isAdded()) {
				// 预热期间已提前 onMount；未 attach 即取消时 Fragment 不会走 onDestroy，补发 destroyed 闭合生命周期。
				getLifecycleStateMachine().onDestroy();
			}
			if (oldSurface != null) {
				ReactSurfaceCleanup.stopThenRun(oldSurface, oldStartTask, null);
			}
		}
	}

	private void finishPushPrewarmWait(int generation, @NonNull String reason) {
		if (generation != pushPrewarmGeneration) {
			return;
		}
		Runnable onReady = pushPrewarmOnReady;
		if (onReady == null) {
			return;
		}
		pushPrewarmGeneration += 1;
		pushPrewarmOnReady = null;
		if (pushPrewarmTimeoutRunnable != null) {
			mainHandler.removeCallbacks(pushPrewarmTimeoutRunnable);
			pushPrewarmTimeoutRunnable = null;
		}
		long elapsedMs = SystemClock.uptimeMillis() - pushPrewarmStartUptimeMs;
		FLog.i(TAG, "ReactFragment#pushPrewarm ready module=" + getModuleName() + " reason=" + reason + " elapsedMs=" + elapsedMs);
		onReady.run();
		if (isAdded()) {
			getReactManager().unregisterPrewarmingFragment(this);
		}
	}

	@Override
	public void onAttach(@NonNull Context context) {
		super.onAttach(context);
		getReactManager().unregisterPrewarmingFragment(this);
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
		cancelPushPrewarm(false);
		super.onDestroyView();
		clearPendingRegisterListener();
		unmountReactView();
		reactRootView = null;
	}

	@Override
	public void onDestroy() {
		cancelPushPrewarm(true);
		super.onDestroy();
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
	public void onPause() {
		super.onPause();
		getLifecycleStateMachine().onHostPause(canEmitReactVisibility());
	}

	private boolean canEmitReactVisibility() {
		return reactSurface != null && isReactModuleRegisterCompleted() && isReactContextResumed();
	}

	@Override
	public void onReload() {
		cancelPushPrewarm(true);
		getLifecycleStateMachine().onReload();
		unmountReactView();
	}

	private void mountReactView(@Nullable ViewGroup container) {
		boolean reusedPrewarmed = initReactRootView(container);
		getReactManager().addReactBridgeReloadListener(this);
		if (!reusedPrewarmed || !getLifecycleStateMachine().isMounted()) {
			getLifecycleStateMachine().onMount();
		}
	}

	private void unmountReactView() {
		getReactManager().removeReactBridgeReloadListener(this);
		getLifecycleStateMachine().onUnmount();
		surfacePrewarmed = false;
		prewarmedStartTask = null;

		if (reactSurface != null) {
			FLog.w(TAG, "销毁页面-：" + getModuleName());
			reactSurface = null;
		}

		if (reactRootView != null) {
			reactRootView.clearSurface(true);
		}

	}

	@Override
	protected boolean onBackPressed() {
		return super.onBackPressed();
	}

	public void signalFirstRenderComplete() {
		boolean canEmit = canEmitReactVisibility() && isResumed() && !isResumingForRedirect();
		getLifecycleStateMachine().onFirstRenderComplete(canEmit);
		if (pushPrewarmOnReady != null) {
			int generation = pushPrewarmGeneration;
			// 等一帧 Choreographer，让 Fabric MountingManager 将当前提交的挂载项同步执行进 ReactSurfaceView。
			Choreographer.getInstance().postFrameCallback(frameTimeNanos -> finishPushPrewarmWait(generation, "firstRender"));
		}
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

	private boolean initReactRootView(@Nullable ViewGroup container) {
		HBDRootView rootView = reactRootView;
		if (rootView == null) {
			throw new IllegalStateException("[Navigation] HBDRootView 还没有创建。");
		}
		if (surfacePrewarmed && reactSurface != null) {
			surfacePrewarmed = false;
			TaskInterface<Void> startTask = prewarmedStartTask;
			prewarmedStartTask = null;
			rootView.attachPrewarmedSurface(reactSurface, startTask);
			return true;
		}
		ReactHost reactHost = getReactManager().getReactHost();
		Bundle initialProps = buildInitialProps(requireActivity(), this, container);
		ReactSurface reactSurface = reactHost.createSurface(requireContext(), getModuleName(), initialProps);
		this.reactSurface = reactSurface;

		rootView.setAppProperties(initialProps);
		rootView.setSurface(reactSurface);
		return false;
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
