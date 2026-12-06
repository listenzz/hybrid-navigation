package com.reactnative.hybridnavigation;

import static com.reactnative.hybridnavigation.Constants.ARG_MODULE_NAME;
import static com.reactnative.hybridnavigation.Constants.ARG_OPTIONS;
import static com.reactnative.hybridnavigation.Constants.ARG_PROPS;
import static com.reactnative.hybridnavigation.Constants.ARG_SCENE_ID;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.CallSuper;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.facebook.react.bridge.Arguments;
import com.facebook.react.bridge.ReactContext;
import com.facebook.react.bridge.ReadableMap;
import com.facebook.react.bridge.WritableMap;
import com.facebook.react.common.LifecycleState;
import com.navigation.androidx.AwesomeFragment;
import com.navigation.androidx.BarStyle;
import com.navigation.androidx.FragmentHelper;
import com.navigation.androidx.PresentableActivity;
import com.navigation.androidx.PresentationStyle;
import com.navigation.androidx.Style;
import com.navigation.androidx.SystemUI;
import com.navigation.androidx.TabBarFragment;
import com.navigation.androidx.TabBarItem;

public class HybridFragment extends AwesomeFragment {

    private static final String SAVED_OPTIONS = "hybrid_options";
    private static final String SAVED_PROPS = "hybrid_props";

    private final ReactManager reactManager = ReactManager.get();

    private Garden garden;
    private final SceneLifecycleStateMachine lifecycleStateMachine = new SceneLifecycleStateMachine(
        this::onSceneLifecycleStateChanged,
        this::isReadyForVisible
    );

    @NonNull
    public SceneLifecycleStateMachine getLifecycleStateMachine() {
        return lifecycleStateMachine;
    }

    protected void onSceneLifecycleStateChanged(@NonNull SceneLifecycleState prevState, @NonNull SceneLifecycleState newState) {
        if (newState == SceneLifecycleState.VISIBLE) {
            applySceneOrientation();
        }
        if (!isReactModuleRegisterCompleted() && newState != SceneLifecycleState.DESTROYED) {
            return;
        }
        emitSceneStateChange(prevState, newState);
    }

    private void emitSceneStateChange(@NonNull SceneLifecycleState prevState, @NonNull SceneLifecycleState newState) {
        NativeEvent nativeEvent = NativeEvent.getInstance();
        if (nativeEvent == null) {
            return;
        }
        WritableMap payload = Arguments.createMap();
        payload.putString("sceneId", getSceneId());
        payload.putString("state", newState.getWireValue());
        payload.putString("prevState", prevState.getWireValue());
        nativeEvent.emitOnSceneStateChange(payload);
    }

    protected boolean isNativeManagedLifecycle() {
        return true;
    }

    protected boolean isReactContextResumed() {
        ReactContext reactContext = getCurrentReactContext();
        return reactContext != null && reactContext.getLifecycleState() == LifecycleState.RESUMED;
    }

    protected boolean canEmitNativeVisibility() {
        return isReactModuleRegisterCompleted() && isReactContextResumed();
    }

    protected boolean isReadyForVisible() {
        return isAdded() && isResumed() && !isResumingForRedirect() && canEmitNativeVisibility();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (isNativeManagedLifecycle()) {
            lifecycleStateMachine.onMount();
            lifecycleStateMachine.onFirstRenderComplete(isResumed() && !isResumingForRedirect() && canEmitNativeVisibility());
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (isResumingForRedirect()) {
            return;
        }
        applySceneOrientation();
        if (isNativeManagedLifecycle()) {
            lifecycleStateMachine.onHostResume(canEmitNativeVisibility());
        }
    }

    void syncPausedVisibilityOnReactContextResumed() {
        if ((isResumed() && !isResumingForRedirect())
            || (!lifecycleStateMachine.isVisible() && !lifecycleStateMachine.isVisibleScheduled())) {
            return;
        }
        if (isNativeManagedLifecycle()) {
            lifecycleStateMachine.onHostPause(isReactContextResumed());
        }
    }

    void syncVisibilityOnReactContextResumed() {
        if (!isResumed() || isResumingForRedirect()) {
            return;
        }
        if (isNativeManagedLifecycle()) {
            lifecycleStateMachine.onHostResume(canEmitNativeVisibility());
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        if (isNativeManagedLifecycle()) {
            // 应用进入后台时不触发 invisible，与 ReactFragment 及 iOS 保持一致
            lifecycleStateMachine.onHostPause(isReactContextResumed());
        }
    }

    @Override
    protected boolean onBeforeRemoveBackPressed() {
        NativeEvent event = NativeEvent.getInstance();
        if (event != null) {
            WritableMap data = Arguments.createMap();
            data.putString("sceneId", getSceneId());
            data.putString("action", "back");
            event.emitOnBeforeRemoveRequest(data);
            return true;
        }
        return false;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (isNativeManagedLifecycle()) {
            lifecycleStateMachine.onUnmount();
        }
    }

    @Nullable
    public OrientationCoordinator getOrientationCoordinator() {
        if (getActivity() instanceof ReactAppCompatActivity reactActivity) {
            return reactActivity.getOrientationCoordinator();
        }
        ReactAppCompatActivity active = reactManager.getActiveActivity();
        return active != null ? active.getOrientationCoordinator() : null;
    }

    @NonNull
    public ReactManager getReactManager() {
        return reactManager;
    }

    public boolean isReactModuleRegisterCompleted() {
        return reactManager.isReactModuleRegisterCompleted();
    }

    protected final ReactContext getCurrentReactContext() {
        return reactManager.getCurrentReactContext();
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            options = savedInstanceState.getBundle(SAVED_OPTIONS);
            props = savedInstanceState.getBundle(SAVED_PROPS);
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        lifecycleStateMachine.onDestroy();
        reactManager.watchMemory(this);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBundle(SAVED_OPTIONS, options);
        outState.putBundle(SAVED_PROPS, props);
    }

    @Override
    protected void onCustomStyle(@NonNull Style style) {
        super.onCustomStyle(style);
        garden = new Garden(this, style);
        if (getPresentationStyle() == PresentationStyle.OverFullScreen) {
            setBackgroundForModal(style);
        }
    }

    private void setBackgroundForModal(@NonNull Style style) {
        int color = mStyle.getScreenBackgroundColor();
        if (Color.alpha(color) == 255) {
            style.setScreenBackgroundColor(Color.TRANSPARENT);
        }
    }

    @NonNull
    @Override
    protected BarStyle preferredStatusBarStyle() {
        if (getPresentationStyle() == PresentationStyle.OverFullScreen && getOptions().getString("statusBarStyle") == null) {
            return SystemUI.activityStatusBarStyle(requireActivity());
        }

        return super.preferredStatusBarStyle();
    }

    @Override
    protected boolean preferredStatusBarHidden() {
        if (getPresentationStyle() == PresentationStyle.OverFullScreen && getOptions().get("statusBarHidden") == null) {
            return SystemUI.isStatusBarHidden(requireActivity().getWindow());
        }

        return super.preferredStatusBarHidden();
    }

    @Override
    protected boolean preferredNavigationBarHidden() {
        if (getPresentationStyle() == PresentationStyle.OverFullScreen && getOptions().get("navigationBarHiddenAndroid") == null) {
            return SystemUI.isNavigationBarHidden(requireActivity().getWindow());
        }
        return super.preferredNavigationBarHidden();
    }

    public Garden getGarden() {
        return garden;
    }

    public void updateOptions(@NonNull ReadableMap options) {
        if (garden != null) {
            garden.updateOptions(options);
            return;
        }
        Bundle patches = Parameters.toBundle(options);
        setOptions(Parameters.mergeOptions(getOptions(), patches));
    }

    @Override
    protected boolean isBackInteractive() {
        if (garden != null) {
            return garden.backInteractive;
        }
        return getOptions().getBoolean("backInteractive", true);
    }

    public boolean shouldAnimatedTransition() {
        OrientationCoordinator coordinator = getOrientationCoordinator();
        if (coordinator != null && coordinator.requiresOrientationChange(this)) {
            return false;
        }
        Bundle options = getOptions();
        return options.getBoolean("animatedTransition", true);
    }

    @Nullable
    public ScreenOrientation getExplicitOrientation() {
        Bundle options = getOptions();
        return ScreenOrientation.fromString(options.getString("orientation"));
    }

    public void applySceneOrientation() {
        OrientationCoordinator coordinator = getOrientationCoordinator();
        if (coordinator != null) {
            coordinator.applyForScene(this);
        }
    }

    public void notifyOrientationOptionsUpdated() {
        OrientationCoordinator coordinator = getOrientationCoordinator();
        if (coordinator != null) {
            coordinator.onSceneOptionsUpdated(this);
        }
    }

    private Bundle options;

    @NonNull
    public Bundle getOptions() {
        if (options == null) {
            Bundle args = FragmentHelper.getArguments(this);
            options = args.getBundle(ARG_OPTIONS);
            if (options == null) {
                options = new Bundle();
            }
        }
        return options;
    }

    public void setOptions(@NonNull Bundle options) {
        this.options = options;
    }

    @Override
    public void setArguments(@Nullable Bundle args) {
        super.setArguments(args);
        setTabBarItemIfNeeded(args);
    }

    private void setTabBarItemIfNeeded(@Nullable Bundle args) {
        if (args == null) {
            return;
        }

        TabBarItem tabBarItem = getTabBarItem();
        if (tabBarItem != null) {
            return;
        }

        Bundle options = args.getBundle(Constants.ARG_OPTIONS);
        if (options == null) {
            return;
        }

        Bundle tabItem = options.getBundle("tabItem");
        if (tabItem == null) {
            return;
        }

        String title = tabItem.getString("title");
        if (title == null) {
            return;
        }

        Bundle icon = tabItem.getBundle("icon");
        if (icon == null) {
            setTabBarItem(new TabBarItem(title));
            return;
        }

        String uri = icon.getString("uri");
        if (uri == null) {
            setTabBarItem(new TabBarItem(title));
            return;
        }

        Bundle unselectedIcon = tabItem.getBundle("unselectedIcon");
        if (unselectedIcon == null) {
            setTabBarItem(new TabBarItem(title, uri));
            return;
        }

        String unselectedUri = unselectedIcon.getString("uri");
        if (unselectedUri == null) {
            setTabBarItem(new TabBarItem(title, uri));
            return;
        }

        setTabBarItem(new TabBarItem(title, uri, unselectedUri));
    }

    private Bundle props;
    private boolean tabBarInsetInjected;

    @NonNull
    public Bundle getProps() {
        if (props == null) {
            Bundle args = FragmentHelper.getArguments(this);
            Bundle rawProps = args.getBundle(ARG_PROPS);
            props = rawProps != null ? new Bundle(rawProps) : new Bundle();
            props.putString(ARG_SCENE_ID, getSceneId());
            tabBarInsetInjected = injectTabBarInset(props);
        } else if (!tabBarInsetInjected && isAdded()) {
            tabBarInsetInjected = injectTabBarInset(props);
        }
        return props;
    }

    private boolean injectTabBarInset(@NonNull Bundle props) {
        TabBarFragment tabBarFragment = getTabBarFragment();
        if (tabBarFragment != null && isAdded()) {
            float tabBarHeightDp = getResources().getDimension(R.dimen.nav_tab_bar_height)
                    / getResources().getDisplayMetrics().density;
            props.putDouble("tabBarInset", tabBarHeightDp);
            return true;
        }
        return false;
    }

    @CallSuper
    public void setAppProperties(@NonNull Bundle props) {
        Bundle copy = new Bundle(props);
        if (isAdded()) {
            copy.putString(ARG_SCENE_ID, getSceneId());
            tabBarInsetInjected = injectTabBarInset(copy);
            this.props = copy;
        } else {
            Bundle args = FragmentHelper.getArguments(this);
            args.putBundle(ARG_PROPS, copy);
            setArguments(args);
            this.props = null;
            this.tabBarInsetInjected = false;
        }
    }

    public String getModuleName() {
        Bundle args = FragmentHelper.getArguments(this);
        return args.getString(ARG_MODULE_NAME);
    }

    public String getPresentingSceneId() {
        Bundle args = FragmentHelper.getArguments(this);
        return args.getString(PresentableActivity.ARG_PRESENTING_SCENE_ID);
    }

}
