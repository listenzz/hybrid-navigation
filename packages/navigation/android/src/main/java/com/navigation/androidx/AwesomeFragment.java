package com.navigation.androidx;

import com.reactnative.hybridnavigation.R;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;

import androidx.annotation.CallSuper;
import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.os.BundleCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

public abstract class AwesomeFragment extends Fragment {

    public static final String TAG = "Navigation";

    static final String ARGS_REQUEST_CODE = "nav_request_code";
    static final String ARGS_CONTAINER_ID = "nav_args_container_id";
    static final String ARGS_PUSH_CALLER_SCENE_ID = "nav_push_caller_scene_id";

    private static final String SAVED_TAB_BAR_ITEM = "nav_tab_bar_item";
    private static final String SAVED_SCENE_ID = "nav_scene_id";
    private static final String SAVED_PRESENTATION_STYLE = "presentation_style";
    private static final String SAVED_CONTAINER_ID = "nav_container_id";
    private static final String SAVED_RESULT_CODE = "nav_result_code";
    private static final String SAVED_RESULT_DATA = "nav_result_data";
    private static final String SAVED_HAS_LOCAL_RESULT = "nav_has_local_result";
    private static final String SAVED_INTERCEPT_BACK_POP = "nav_intercept_back_pop";
    private static final String SAVED_INTERCEPT_BACK_DISMISS = "nav_intercept_back_dismiss";

    private PresentableActivity mPresentableActivity;
    private final LifecycleDelegate mLifecycleDelegate = new LifecycleDelegate(this);
    private final PresentationDelegate mPresentationDelegate = new PresentationDelegate(this);
    private final StackDelegate mStackDelegate = new StackDelegate(this);
    private int mContainerId = View.NO_ID;

    protected Style mStyle;

    // -------- lifecycle --------

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        Activity activity = getActivity();
        if (activity instanceof PresentableActivity presentableActivity) {
            mPresentableActivity = presentableActivity;
            mPresentationDelegate.setPresentableActivity(mPresentableActivity);
        }
    }

    @Override
    public void onDetach() {
        mPresentableActivity = null;
        mPresentationDelegate.setPresentableActivity(null);
        super.onDetach();
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            mSceneId = savedInstanceState.getString(SAVED_SCENE_ID);
            mTabBarItem = BundleCompat.getParcelable(savedInstanceState, SAVED_TAB_BAR_ITEM, TabBarItem.class);
            mContainerId = savedInstanceState.getInt(SAVED_CONTAINER_ID, View.NO_ID);
            mResultCode = savedInstanceState.getInt(SAVED_RESULT_CODE, 0);
            mResult = savedInstanceState.getBundle(SAVED_RESULT_DATA);
            mHasLocalResult = savedInstanceState.getBoolean(SAVED_HAS_LOCAL_RESULT, false);
            mInterceptBackPop = savedInstanceState.getBoolean(SAVED_INTERCEPT_BACK_POP, false);
            mInterceptBackDismiss = savedInstanceState.getBoolean(SAVED_INTERCEPT_BACK_DISMISS, false);
            String style = savedInstanceState.getString(SAVED_PRESENTATION_STYLE);
            if (style != null) {
                try {
                    setPresentationStyle(PresentationStyle.valueOf(style));
                } catch (IllegalArgumentException ignored) {
                    setPresentationStyle(PresentationStyle.CurrentContext);
                }
            }
        }

        if (mInterceptBackPop || mInterceptBackDismiss) {
            setNeedsBackPressedCallbackUpdate();
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(SAVED_SCENE_ID, mSceneId);
        outState.putParcelable(SAVED_TAB_BAR_ITEM, mTabBarItem);
        outState.putString(SAVED_PRESENTATION_STYLE, mPresentationStyle.name());
        outState.putInt(SAVED_CONTAINER_ID, mContainerId);
        outState.putInt(SAVED_RESULT_CODE, mResultCode);
        outState.putBundle(SAVED_RESULT_DATA, mResult);
        outState.putBoolean(SAVED_HAS_LOCAL_RESULT, mHasLocalResult);
        outState.putBoolean(SAVED_INTERCEPT_BACK_POP, mInterceptBackPop);
        outState.putBoolean(SAVED_INTERCEPT_BACK_DISMISS, mInterceptBackDismiss);
    }

    @Override
    @NonNull
    public LayoutInflater onGetLayoutInflater(@Nullable Bundle savedInstanceState) {
        inflateStyle();
        LayoutInflater layoutInflater = super.onGetLayoutInflater(savedInstanceState);
        if (mStackDelegate.hasStackParent()) {
            return mStackDelegate.onGetLayoutInflater(layoutInflater, savedInstanceState);
        }

        return layoutInflater;
    }

    private void inflateStyle() {
        if (mStyle != null) {
            return;
        }

        if (mPresentableActivity == null) {
            Activity activity = getActivity();
            if (!(activity instanceof PresentableActivity presentableActivity)) {
                throw new IllegalArgumentException("Activity must implement PresentableActivity!");
            }
            mPresentableActivity = presentableActivity;
            mPresentationDelegate.setPresentableActivity(mPresentableActivity);
        }
        if (mPresentableActivity == null || mPresentableActivity.getStyle() == null) {
            return;
        }

        try {
            mStyle = mPresentableActivity.getStyle().clone();
            onCustomStyle(mStyle);
        } catch (CloneNotSupportedException e) {
            e.printStackTrace();
            mStyle = mPresentableActivity.getStyle();
        }
    }

    protected void onCustomStyle(@NonNull Style style) {

    }

    @CallSuper
    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        captureContainerId(view);
        if (isLeafAwesomeFragment()) {
            setBackgroundDrawable();
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        captureContainerId(getView());
    }

    private void captureContainerId(@Nullable View view) {
        if (view != null && view.getParent() instanceof ViewGroup parent && parent.getId() != View.NO_ID) {
            mContainerId = parent.getId();
        }
    }

    public int getContainerId() {
        if (mContainerId != View.NO_ID) {
            return mContainerId;
        }
        Bundle args = getArguments();
        if (args != null) {
            int argId = args.getInt(ARGS_CONTAINER_ID, View.NO_ID);
            if (argId != View.NO_ID) {
                mContainerId = argId;
                return mContainerId;
            }
        }
        captureContainerId(getView());
        if (mContainerId != View.NO_ID) {
            return mContainerId;
        }
        return getParentFragment() == null ? android.R.id.content : View.NO_ID;
    }

    public boolean isLeafAwesomeFragment() {
        return true;
    }

    protected final Style ensureStyle() {
        if (mStyle == null) {
            inflateStyle();
        }
        return mStyle;
    }

    private void setBackgroundDrawable() {
        Style style = ensureStyle();
        if (style != null) {
            requireView().setBackground(new ColorDrawable(style.getScreenBackgroundColor()));
        }
    }

    @NonNull
    public Window getWindow() {
        return requireActivity().getWindow();
    }

    @NonNull
    public List<AwesomeFragment> getChildAwesomeFragments() {
        if (isAdded()) {
            return FragmentHelper.getFragments(getChildFragmentManager());
        }
        return Collections.emptyList();
    }

    @Nullable
    public AwesomeFragment getParentAwesomeFragment() {
        Fragment fragment = getParentFragment();
        if (fragment instanceof AwesomeFragment) {
            return (AwesomeFragment) fragment;
        }

        return null;
    }

    @Override
    @CallSuper
    public void onResume() {
        super.onResume();
        if (isLeafAwesomeFragment() && !isResumingForRedirect()) {
            // Log.i(TAG, getDebugTag() + "#onResume");
            setNeedsLayoutInDisplayCutoutModeUpdate();
            setNeedsStatusBarAppearanceUpdate();
            setNeedsNavigationBarAppearanceUpdate();
        }
    }

    @Override
    @CallSuper
    public void onPause() {
        super.onPause();
        // Log.i(TAG, getDebugTag() + "#onPause");
    }

    @Override
    @CallSuper
    public void onDestroyView() {
        mStackDelegate.cancelScrim();
        super.onDestroyView();
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        if (isResumed() && isLeafAwesomeFragment()) {
            setNeedsLayoutInDisplayCutoutModeUpdate();
        }
        super.onConfigurationChanged(newConfig);
    }

    protected boolean preferredDisplayCutoutWhenLandscape() {
        AwesomeFragment child = childFragmentForAppearance();
        if (child != null) {
            return child.preferredDisplayCutoutWhenLandscape();
        }
        Style style = ensureStyle();
        return style == null || style.isDisplayCutoutWhenLandscape();
    }

    public void setNeedsLayoutInDisplayCutoutModeUpdate() {
        if (!isResumed()) {
            return;
        }
        AwesomeFragment parent = getParentAwesomeFragment();
        if (parent != null) {
            parent.setNeedsLayoutInDisplayCutoutModeUpdate();
            return;
        }
        int orientation = getResources().getConfiguration().orientation;
        boolean displayCutout = preferredDisplayCutoutWhenLandscape() || orientation == Configuration.ORIENTATION_PORTRAIT;
        SystemUI.setRenderContentInShortEdgeCutoutAreas(getWindow(), displayCutout);
    }

    private TransitionAnimation mAnimation = null;
    private boolean mInterceptBackPop = false;
    private boolean mInterceptBackDismiss = false;

    public void setAnimation(@Nullable TransitionAnimation animation) {
        mAnimation = animation;
    }

    @NonNull
    public TransitionAnimation getAnimation() {
        if (mAnimation == null) {
            mAnimation = TransitionAnimation.None;
        }
        return mAnimation;
    }

    @Override
    @CallSuper
    public Animation onCreateAnimation(int transit, boolean enter, int nextAnim) {
        // Log.i(TAG, getDebugTag() + "  " + " transit:" + transit + " enter:" + enter + " nextAnim:" + nextAnim + " isAdd:" + isAdded() + " inRemoving:" + isRemoving());

        AwesomeFragment parent = getParentAwesomeFragment();
        if (parent != null && FragmentHelper.isRemoving(parent)) {
            return AnimationUtils.loadAnimation(requireContext(), R.anim.nav_delay);
        }

        Animation anim = createOurAnimation(transit, enter, nextAnim);

        mStackDelegate.drawScrimIfNeeded(transit, enter, anim);

        return anim;
    }

    public boolean isInterceptBackPop() {
        return mInterceptBackPop;
    }

    public boolean isInterceptBackDismiss() {
        return mInterceptBackDismiss;
    }

    public void setBeforeRemovePolicy(boolean interceptPop, boolean interceptDismiss) {
        mInterceptBackPop = interceptPop;
        mInterceptBackDismiss = interceptDismiss;
        setNeedsBackPressedCallbackUpdate();
    }

    protected boolean onBeforeRemoveBackPressed() {
        return false;
    }

    @Nullable
    private Animation createOurAnimation(int transit, boolean enter, int nextAnim) {
        TransitionAnimation animation = getAnimation();
        if (transit == FragmentTransaction.TRANSIT_FRAGMENT_OPEN) {
            if (enter) {
                return AnimationUtils.loadAnimation(requireContext(), nextAnim == 0 ? animation.enter : nextAnim);
            }
            return AnimationUtils.loadAnimation(requireContext(), nextAnim == 0 ? animation.exit : nextAnim);
        }

        if (transit == FragmentTransaction.TRANSIT_FRAGMENT_CLOSE) {
            if (enter) {
                return AnimationUtils.loadAnimation(requireContext(), nextAnim == 0 ? animation.popEnter : nextAnim);
            }
            return AnimationUtils.loadAnimation(requireContext(), nextAnim == 0 ? animation.popExit : nextAnim);
        }

        return null;
    }

    @NonNull
    public Runnable scheduleTaskAtStarted(Runnable runnable) {
        return mLifecycleDelegate.scheduleTaskAtStarted(runnable);
    }

    @NonNull
    public Runnable scheduleTaskAtStarted(@NonNull Runnable runnable, @Nullable Runnable onCancelled) {
        return mLifecycleDelegate.scheduleTaskAtStarted(runnable, onCancelled);
    }

    public void setActivityRootFragment(AwesomeFragment root) {
        if (mPresentableActivity != null) {
            mPresentableActivity.setActivityRootFragment(root);
        }
    }

    public String getDebugTag() {
        return "[" + getClass().getSimpleName() + "]";
    }

    private String mSceneId;

    @NonNull
    public String getSceneId() {
        if (mSceneId == null) {
            mSceneId = UUID.randomUUID().toString();
        }
        return mSceneId;
    }

    protected final boolean dispatchBackPressed() {
        FragmentManager fragmentManager = getChildFragmentManager();

        Fragment fragment = fragmentManager.getPrimaryNavigationFragment();
        if (fragment instanceof AwesomeFragment) {
            AwesomeFragment child = (AwesomeFragment) fragment;
            return child.dispatchBackPressed() || onBackPressed();
        }

        int count = fragmentManager.getBackStackEntryCount();
        if (count > 0) {
            FragmentManager.BackStackEntry backStackEntry = fragmentManager.getBackStackEntryAt(count - 1);
            Fragment found = fragmentManager.findFragmentByTag(backStackEntry.getName());
            AwesomeFragment child = found instanceof AwesomeFragment awesomeFragment ? awesomeFragment : null;
            return (child != null && child.dispatchBackPressed()) || onBackPressed();
        }

        return onBackPressed();
    }

    public boolean dispatchBackPressedFromHost() {
        return dispatchBackPressed();
    }

    public boolean canInterceptBeforeRemoveBack() {
        if (!isBackInteractive()) {
            return false;
        }
        StackFragment stackFragment = getStackFragment();
        if (stackFragment != null && !isStackRoot()) {
            return mInterceptBackPop;
        }
        return getPresentingFragment() != null && mInterceptBackDismiss;
    }

    protected boolean onBackPressed() {
        View root = getView();
        if (root != null && SystemUI.isImeVisible(root)) {
            SystemUI.hideIme(getWindow());
            return true;
        }

        if (!isBackInteractive()) {
            return true;
        }

        if (canInterceptBeforeRemoveBack() && onBeforeRemoveBackPressed()) {
            return true;
        }

        return false;
    }

    public boolean canConsumeBackPressed() {
        if (!isAdded()) {
            return false;
        }

        FragmentManager fragmentManager = getChildFragmentManager();
        Fragment primary = fragmentManager.getPrimaryNavigationFragment();
        if (primary instanceof AwesomeFragment primaryAwesome) {
            if (primaryAwesome.canConsumeBackPressed()) {
                return true;
            }
        } else {
            int count = fragmentManager.getBackStackEntryCount();
            if (count > 0) {
                FragmentManager.BackStackEntry backStackEntry = fragmentManager.getBackStackEntryAt(count - 1);
                Fragment found = fragmentManager.findFragmentByTag(backStackEntry.getName());
                if (found instanceof AwesomeFragment child && child.canConsumeBackPressed()) {
                    return true;
                }
            }
        }

        return !isBackInteractive() || canInterceptBeforeRemoveBack();
    }

    public void setNeedsBackPressedCallbackUpdate() {
        if (mPresentableActivity != null) {
            mPresentableActivity.updateBackPressedCallbackState();
            return;
        }
        Activity activity = getActivity();
        if (activity instanceof PresentableActivity presentableActivity) {
            presentableActivity.updateBackPressedCallbackState();
        }
    }

    // -------- result --------

    private int mRequestCode;
    private int mResultCode;
    private Bundle mResult;
    private boolean mHasLocalResult;

    public boolean hasLocalResult() {
        return mHasLocalResult;
    }

    public void setLocalResult(int resultCode, Bundle data) {
        mResult = data;
        mResultCode = resultCode;
        mHasLocalResult = true;
    }

    public void restoreLocalResult(boolean hasLocalResult, int resultCode, @Nullable Bundle data) {
        mHasLocalResult = hasLocalResult;
        mResultCode = hasLocalResult ? resultCode : 0;
        mResult = hasLocalResult ? data : null;
    }

    public void setResult(int resultCode, Bundle data) {
        setLocalResult(resultCode, data);
    }

    public void setRequestCode(int requestCode) {
        mRequestCode = requestCode;
        Bundle args = FragmentHelper.getArguments(this);
        args.putInt(ARGS_REQUEST_CODE, requestCode);
        if (!isStateSaved()) {
            setArguments(args);
        }
    }

    public int getRequestCode() {
        if (mRequestCode == 0) {
            Bundle args = FragmentHelper.getArguments(this);
            mRequestCode = args.getInt(ARGS_REQUEST_CODE);
        }
        return mRequestCode;
    }

    public void setPushCallerSceneId(@Nullable String sceneId) {
        Bundle args = FragmentHelper.getArguments(this);
        if (sceneId != null && !sceneId.isEmpty()) {
            args.putString(ARGS_PUSH_CALLER_SCENE_ID, sceneId);
        } else {
            args.remove(ARGS_PUSH_CALLER_SCENE_ID);
        }
        if (!isStateSaved()) {
            setArguments(args);
        }
    }

    @Nullable
    public String getPushCallerSceneId() {
        Bundle args = getArguments();
        return args != null ? args.getString(ARGS_PUSH_CALLER_SCENE_ID) : null;
    }

    public int getResultCode() {
        return mResultCode;
    }

    public Bundle getResultData() {
        return mResult;
    }

    public void onFragmentResult(int requestCode, int resultCode, @Nullable Bundle data) {
        // Log.i(TAG, toString() + "#onFragmentResult requestCode=" + requestCode + " resultCode=" + resultCode + " data=" + data);
        if (this instanceof TabBarFragment) {
            AwesomeFragment child = ((TabBarFragment) this).getSelectedFragment();
            dispatchChildFragmentResult(requestCode, resultCode, data, child);
            return;
        }

        if (this instanceof StackFragment) {
            AwesomeFragment child = ((StackFragment) this).getTopFragment();
            dispatchChildFragmentResult(requestCode, resultCode, data, child);
            return;
        }

        if (this instanceof DrawerFragment drawer) {
            AwesomeFragment child = drawer.isMenuPrimary() ? drawer.getMenuFragment() : drawer.getContentFragment();
            dispatchChildFragmentResult(requestCode, resultCode, data, child);
            return;
        }

        List<AwesomeFragment> fragments = getChildAwesomeFragments();
        for (AwesomeFragment child : fragments) {
            child.onFragmentResult(requestCode, resultCode, data);
        }
    }

    private void dispatchChildFragmentResult(int requestCode, int resultCode, @Nullable Bundle data, @Nullable AwesomeFragment child) {
        if (child == null) {
            return;
        }
        child.onFragmentResult(requestCode, resultCode, data);
    }

    // ------- presentation -----

    public void presentFragment(@NonNull final AwesomeFragment fragment, final int requestCode) {
        presentFragment(fragment, requestCode, () -> {
        });
    }

    public void presentFragment(@NonNull final AwesomeFragment fragment, final int requestCode, @NonNull Runnable completion) {
        presentFragment(fragment, requestCode, completion, TransitionAnimation.Present);
    }

    public void presentFragment(@NonNull final AwesomeFragment fragment, final int requestCode, @NonNull Runnable completion, @NonNull TransitionAnimation animation) {
        scheduleTaskAtStarted(() -> mPresentationDelegate.presentFragment(fragment, requestCode, completion, animation));
    }

    public void dismissFragment() {
        dismissFragment(() -> {
        });
    }

    public void dismissFragment(@NonNull Runnable completion) {
        dismissFragment(completion, TransitionAnimation.Present);
    }

    public void dismissFragment(@NonNull Runnable completion, @NonNull TransitionAnimation animation) {
        scheduleTaskAtStarted(() -> mPresentationDelegate.dismissFragment(completion, animation));
    }

    @Nullable
    public AwesomeFragment getPresentedFragment() {
        return mPresentationDelegate.getPresentedFragment();
    }

    @Nullable
    public AwesomeFragment getPresentingFragment() {
        return mPresentationDelegate.getPresentingFragment();
    }

    private PresentationStyle mPresentationStyle = PresentationStyle.CurrentContext;

    public void setPresentationStyle(@Nullable PresentationStyle style) {
        mPresentationStyle = style != null ? style : PresentationStyle.CurrentContext;
    }

    public PresentationStyle getPresentationStyle() {
        return mPresentationStyle;
    }

    // ------- statusBar --------

    @Nullable
    protected AwesomeFragment childFragmentForAppearance() {
        return null;
    }

    @NonNull
    protected BarStyle preferredStatusBarStyle() {
        AwesomeFragment child = childFragmentForAppearance();
        if (child != null) {
            return child.preferredStatusBarStyle();
        }

        Style style = ensureStyle();
        return style != null ? style.getStatusBarStyle() : BarStyle.DarkContent;
    }

    protected boolean preferredStatusBarHidden() {
        AwesomeFragment child = childFragmentForAppearance();
        if (child != null) {
            return child.preferredStatusBarHidden();
        }

        Style style = ensureStyle();
        return style != null && style.isStatusBarHidden();
    }

    public void setNeedsStatusBarAppearanceUpdate() {
        if (!isResumed()) {
            return;
        }

        AwesomeFragment parent = getParentAwesomeFragment();
        if (parent != null) {
            parent.setNeedsStatusBarAppearanceUpdate();
            return;
        }

        setStatusBarHidden(preferredStatusBarHidden());
        setStatusBarStyle(preferredStatusBarStyle());
    }

    private void setStatusBarStyle(BarStyle barStyle) {
        SystemUI.setStatusBarStyle(getWindow(), barStyle == BarStyle.DarkContent);
    }

    private void setStatusBarHidden(boolean hidden) {
        SystemUI.setStatusBarHidden(getWindow(), hidden);
    }

    // ------- NavigationBar --------
    @ColorInt
    protected int preferredNavigationBarColor() {
        AwesomeFragment child = childFragmentForAppearance();
        if (child != null) {
            return child.preferredNavigationBarColor();
        }

        if (SystemUI.isGestureNavigationEnabled(getContentResolver())) {
            return Color.TRANSPARENT;
        }

        Style style = ensureStyle();
        if (style == null) {
            return Color.WHITE;
        }
        if (style.getNavigationBarColor() != Style.INVALID_COLOR) {
            return style.getNavigationBarColor();
        }

        return style.getScreenBackgroundColor();
    }

    @NonNull
    protected BarStyle preferredNavigationBarStyle() {
        AwesomeFragment child = childFragmentForAppearance();
        if (child != null) {
            return child.preferredNavigationBarStyle();
        }

        int navColor = preferredNavigationBarColor();
        if (navColor == Color.TRANSPARENT) {
            Style style = ensureStyle();
            if (style == null) {
                return BarStyle.DarkContent;
            }
            int bgColor = style.getNavigationBarColor() != Style.INVALID_COLOR
                    ? style.getNavigationBarColor()
                    : style.getScreenBackgroundColor();
            return AppUtils.isDark(bgColor) && AppUtils.isOpaque(bgColor)
                    ? BarStyle.LightContent
                    : BarStyle.DarkContent;
        }

        if (AppUtils.isDark(navColor) && AppUtils.isOpaque(navColor)) {
            return BarStyle.LightContent;
        }

        return BarStyle.DarkContent;
    }

    protected boolean preferredNavigationBarHidden() {
        AwesomeFragment child = childFragmentForAppearance();
        if (child != null) {
            return child.preferredNavigationBarHidden();
        }

        Style style = ensureStyle();
        return style != null && style.isNavigationBarHidden();
    }

    public void setNeedsNavigationBarAppearanceUpdate() {
        if (!isResumed()) {
            return;
        }

        AwesomeFragment parent = getParentAwesomeFragment();
        if (parent != null) {
            parent.setNeedsNavigationBarAppearanceUpdate();
            return;
        }

        setNavigationBarColor(preferredNavigationBarColor());
        setNavigationBarHidden(preferredNavigationBarHidden());
        setNavigationBarStyle(preferredNavigationBarStyle());
    }

    private void setNavigationBarStyle(BarStyle barStyle) {
        SystemUI.setNavigationBarStyle(getWindow(), barStyle == BarStyle.DarkContent);
    }

    private void setNavigationBarColor(int color) {
        SystemUI.setNavigationBarColor(getWindow(), color);
    }

    private void setNavigationBarHidden(boolean hidden) {
        SystemUI.setNavigationBarHidden(getWindow(), hidden);
    }

    // ------ StackFragment -----

    /** The covered stack entry can resume while a redirect prepares its return state. */
    public final boolean isResumingForRedirect() {
        AwesomeFragment parent = getParentAwesomeFragment();
        if (parent instanceof StackFragment stack && stack.isRedirectPrecursor(this)) {
            return true;
        }
        return parent != null && parent.isResumingForRedirect();
    }

    @NonNull
    public StackFragment requireStackFragment() {
        StackFragment stackFragment = getStackFragment();
        if (stackFragment == null) {
            throw new NullPointerException("StackFragment is null, make sure this fragment is wrapped in A StackFragment.");
        }
        return stackFragment;
    }

    @Nullable
    public StackFragment getStackFragment() {
        if (this instanceof StackFragment) {
            return (StackFragment) this;
        }

        AwesomeFragment parent = getParentAwesomeFragment();
        if (parent != null) {
            return parent.getStackFragment();
        }

        return null;
    }

    public boolean isStackRoot() {
        return mStackDelegate.isStackRoot();
    }

    protected boolean isBackInteractive() {
        return true;
    }

    // ------ TabBarFragment -------

    @NonNull
    public TabBarFragment requireTabBarFragment() {
        TabBarFragment tabBarFragment = getTabBarFragment();
        if (tabBarFragment == null) {
            throw new NullPointerException("TabBarFragment is null, make sure this fragment is wrapped in a TabBarFragment.");
        }
        return tabBarFragment;
    }

    @Nullable
    public TabBarFragment getTabBarFragment() {
        if (this instanceof TabBarFragment) {
            return (TabBarFragment) this;
        }

        AwesomeFragment parent = getParentAwesomeFragment();
        if (parent != null) {
            return parent.getTabBarFragment();
        }

        return null;
    }

    private TabBarItem mTabBarItem;

    public void setTabBarItem(@Nullable TabBarItem item) {
        mTabBarItem = item;
    }

    @Nullable
    public TabBarItem getTabBarItem() {
        return mTabBarItem;
    }

    // ------ DrawerFragment -------

    @NonNull
    public DrawerFragment requireDrawerFragment() {
        DrawerFragment drawerFragment = getDrawerFragment();
        if (drawerFragment == null) {
            throw new NullPointerException("DrawerFragment is null, make sure this fragment is wrapped in a DrawerFragment.");
        }
        return drawerFragment;
    }

    @Nullable
    public DrawerFragment getDrawerFragment() {
        if (this instanceof DrawerFragment) {
            return (DrawerFragment) this;
        }

        AwesomeFragment parent = getParentAwesomeFragment();
        if (parent != null) {
            return parent.getDrawerFragment();
        }

        return null;
    }

    public ContentResolver getContentResolver() {
        return requireActivity().getContentResolver();
    }

}
