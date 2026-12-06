package com.navigation.androidx;

import com.reactnative.hybridnavigation.R;

import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.GravityCompat;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.lifecycle.Lifecycle;

public class DrawerFragment extends AwesomeFragment implements HybridDrawerLayout.DrawerListener {

    private static final String MIN_DRAWER_MARGIN_KEY = "MIN_DRAWER_MARGIN_KEY";
    private static final String MAX_DRAWER_WIDTH_KEY = "MAX_DRAWER_WIDTH_KEY";
    private static final String MENU_INTERACTIVE_KEY = "MENU_INTERACTIVE_KEY";
    private static final String MENU_OPENED_KEY = "MENU_OPENED_KEY";
    private static final float DRAWER_ANIMATION_CONTENT_CORNER_RADIUS_DP = 18;
    private static final float DRAWER_ANIMATION_CONTENT_ELEVATION_DP = 16;
    private static final float DRAWER_ANIMATION_CONTENT_DIMMING_ALPHA = 0.08f;
    private static final float DRAWER_ANIMATION_MENU_OVERLAY_ALPHA = 0.34f;

    private HybridDrawerLayout mDrawerLayout;
    private FrameLayout mContentLayout;
    private FrameLayout mMenuLayout;
    private View mContentDimmingView;
    private View mMenuGradientOverlayView;
    private int mMinDrawerMargin = 64; // dp
    private int mMaxDrawerWidth; // dp
    private float mContentCornerRadius;
    private float mContentElevation;
    private float mDrawerProgress;
    private boolean mDrawerGestureHapticPerformed;
    private boolean mDrawerUserDragging;
    private float mDrawerDragStartProgress;
    private boolean mMenuInteractive = true;
    @Nullable
    private Runnable mPendingDrawerActionCompletion;
    @Nullable
    private HybridDrawerLayout.DrawerListener mPendingDrawerActionListener;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.nav_fragment_drawer, container, false);
        mDrawerLayout = root.findViewById(R.id.drawer);
        mContentLayout = mDrawerLayout.findViewById(R.id.drawer_content);
        mMenuLayout = mDrawerLayout.findViewById(R.id.drawer_menu);
        mContentCornerRadius = AppUtils.dp2px(requireContext(), DRAWER_ANIMATION_CONTENT_CORNER_RADIUS_DP);
        mContentElevation = AppUtils.dp2px(requireContext(), DRAWER_ANIMATION_CONTENT_ELEVATION_DP);

        mDrawerLayout.setScrimColor(Color.TRANSPARENT);
        mDrawerLayout.setDrawerElevation(0);
        mDrawerLayout.addDrawerListener(this);
        syncMenuBackdropColor();

        if (savedInstanceState != null) {
            mMinDrawerMargin = savedInstanceState.getInt(MIN_DRAWER_MARGIN_KEY, 64);
            mMaxDrawerWidth = savedInstanceState.getInt(MAX_DRAWER_WIDTH_KEY);
            mMenuInteractive = savedInstanceState.getBoolean(MENU_INTERACTIVE_KEY, true);
        }

        mDrawerLayout.setDrawerWidthConstraints(
                AppUtils.dp2px(requireContext(), mMinDrawerMargin),
                AppUtils.dp2px(requireContext(), mMaxDrawerWidth)
        );
        mMenuLayout.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if ((right - left) != (oldRight - oldLeft) && mContentLayout != null) {
                applyDrawerProgress(v, mDrawerProgress);
            }
        });

        setupDrawerChromeViews();

        return root;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (savedInstanceState != null) {
            boolean restoredOpened = savedInstanceState.getBoolean(MENU_OPENED_KEY, false);
            syncMenuBackdropColor();
            bringDrawerChromeToFront();
            if (restoredOpened && mDrawerLayout != null) {
                mDrawerLayout.openDrawer(GravityCompat.START);
            }
            updateMenuGestureState();
            return;
        }

        if (mContentFragment == null) {
            throw new IllegalArgumentException("必须调用 `setContentFragment` 设置 contentFragment");
        }
        if (mMenuFragment == null) {
            throw new IllegalArgumentException("必须调用 `setMenuFragment` 设置 menuFragment");
        }

        addContentFragment();
        addMenuFragment();
        syncMenuBackdropColor();
        bringDrawerChromeToFront();
        updateMenuGestureState();
    }

    private void addContentFragment() {
        FragmentManager fragmentManager = getChildFragmentManager();
        FragmentTransaction transaction = fragmentManager.beginTransaction();
        transaction.add(R.id.drawer_content, mContentFragment, mContentFragment.getSceneId());
        transaction.setPrimaryNavigationFragment(mContentFragment); // primary
        transaction.setMaxLifecycle(mContentFragment, Lifecycle.State.RESUMED);
        transaction.commitNow();
    }

    private void addMenuFragment() {
        FragmentManager fragmentManager = getChildFragmentManager();
        FragmentTransaction transaction = fragmentManager.beginTransaction();
        transaction.add(R.id.drawer_menu, mMenuFragment, mMenuFragment.getSceneId());
        transaction.setMaxLifecycle(mMenuFragment, Lifecycle.State.STARTED);
        transaction.hide(mMenuFragment);
        transaction.commitNow();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (isResumingForRedirect()) {
            return;
        }
        opened = opening = isMenuOpened();
        closed = !isMenuOpened();
        requestMenuGestureStateUpdate();
    }

    @Override
    public void onPause() {
        if (mDrawerLayout != null) {
            mDrawerLayout.setOpenGestureEnabled(false);
            mDrawerLayout.cancelActiveGesture();
        }
        super.onPause();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (hidden) {
            if (mDrawerLayout != null) {
                mDrawerLayout.setOpenGestureEnabled(false);
            }
            return;
        }
        requestMenuGestureStateUpdate();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(MIN_DRAWER_MARGIN_KEY, mMinDrawerMargin);
        outState.putInt(MAX_DRAWER_WIDTH_KEY, mMaxDrawerWidth);
        outState.putBoolean(MENU_INTERACTIVE_KEY, mMenuInteractive);
        outState.putBoolean(MENU_OPENED_KEY, isMenuOpened());
    }

    @Override
    public void onDestroyView() {
        clearPendingDrawerAction();
        if (mDrawerLayout != null) {
            mDrawerLayout.removeDrawerListener(this);
        }
        mDrawerLayout = null;
        mContentLayout = null;
        mMenuLayout = null;
        mContentDimmingView = null;
        mMenuGradientOverlayView = null;
        super.onDestroyView();
    }

    @Override
    public boolean isLeafAwesomeFragment() {
        return false;
    }

    @Nullable
    @Override
    protected AwesomeFragment childFragmentForAppearance() {
        return getContentFragment();
    }

    @Override
    protected boolean onBackPressed() {
        if (isMenuOpened()) {
            closeMenu();
            return true;
        }
        return super.onBackPressed();
    }

    @Override
    public boolean canConsumeBackPressed() {
        if (!isAdded()) {
            return false;
        }
        if (isMenuOpened()) {
            return true;
        }
        AwesomeFragment content = getContentFragment();
        return content != null && content.canConsumeBackPressed();
    }

    private boolean closed = true;
    private boolean opened = false;
    private boolean closing;
    private boolean opening;

    @Override
    public void onDrawerSlide(@NonNull View drawerView, float slideOffset) {
        applyDrawerProgress(drawerView, slideOffset);
        maybePerformDrawerGestureHaptic(slideOffset);

        if (slideOffset != 0) {
            if (closed) {
                if (!opening) {
                    opening = true;
                    showMenuFragment();
                    setNeedsStatusBarAppearanceUpdate();
                }
            } else if (opened) {
                if (!closing) {
                    closing = true;
                    setNeedsStatusBarAppearanceUpdate();
                }
            }
        }

        if (slideOffset == 0) {
            closed = true;
            opened = false;
            opening = false;
            hideMenuFragment();
            applyDrawerProgress(drawerView, 0);
            updateMenuGestureState();
            setNeedsStatusBarAppearanceUpdate();
            setNeedsBackPressedCallbackUpdate();
        } else if (slideOffset == 1) {
            opened = true;
            closed = false;
            closing = false;
            applyDrawerProgress(drawerView, 1);
            updateMenuGestureState();
            setNeedsBackPressedCallbackUpdate();
        }
    }

    @Override
    public void onDrawerOpened(@NonNull View drawerView) {
        scheduleTaskAtStarted(() -> {
            if (!isAdded() || !isMenuOpened()) {
                return;
            }
            AwesomeFragment menu = getMenuFragment();
            AwesomeFragment content = getContentFragment();

            if (menu == null || content == null) {
                return;
            }

            applyDrawerProgress(drawerView, 1);

            FragmentManager fragmentManager = getChildFragmentManager();
            if (fragmentManager.isStateSaved()) {
                return;
            }
            fragmentManager.beginTransaction()
                    .show(menu)
                    .setPrimaryNavigationFragment(menu)
                    .setMaxLifecycle(menu, Lifecycle.State.RESUMED)
                    .commitNow();
            bringDrawerChromeToFront();

            View menuView = menu.getView();
            if (menuView != null) {
                menuView.setClickable(true);
            }
            updateMenuGestureState();
            setNeedsBackPressedCallbackUpdate();
        });
    }

    @Override
    public void onDrawerClosed(@NonNull View drawerView) {
        scheduleTaskAtStarted(() -> {
            if (!isAdded() || isMenuOpened()) {
                return;
            }
            AwesomeFragment menu = getMenuFragment();
            AwesomeFragment content = getContentFragment();
            if (menu == null || content == null) {
                return;
            }

            applyDrawerProgress(drawerView, 0);

            FragmentManager fragmentManager = getChildFragmentManager();
            if (fragmentManager.isStateSaved()) {
                return;
            }
            fragmentManager.beginTransaction()
                    .hide(menu)
                    .setPrimaryNavigationFragment(content)
                    .setMaxLifecycle(menu, Lifecycle.State.STARTED)
                    .commitNow();
            updateMenuGestureState();
            setNeedsBackPressedCallbackUpdate();
        });
    }

    @Override
    public void onDrawerStateChanged(int newState) {
        if (newState == HybridDrawerLayout.STATE_DRAGGING) {
            mDrawerUserDragging = true;
            mDrawerGestureHapticPerformed = false;
            mDrawerDragStartProgress = mDrawerProgress;
        } else if (newState == HybridDrawerLayout.STATE_IDLE) {
            mDrawerUserDragging = false;
            mDrawerGestureHapticPerformed = false;
        }
    }

    private AwesomeFragment mContentFragment;

    public void setContentFragment(final AwesomeFragment fragment) {
        if (isAdded()) {
            throw new IllegalStateException("DrawerFragment 已处于 added 状态，不可以再设置 contentFragment");
        }
        mContentFragment = fragment;
    }

    @Nullable
    public AwesomeFragment getContentFragment() {
        if (isAdded()) {
            return (AwesomeFragment) getChildFragmentManager().findFragmentById(R.id.drawer_content);
        }
        return null;
    }

    @NonNull
    public AwesomeFragment requireContentFragment() {
        AwesomeFragment fragment = getContentFragment();
        if (fragment == null) {
            throw new NullPointerException("No content fragment");
        }
        return fragment;
    }

    private AwesomeFragment mMenuFragment;

    public void setMenuFragment(AwesomeFragment fragment) {
        if (isAdded()) {
            throw new IllegalStateException("DrawerFragment 已处于 added 状态，不可以再设置 menuFragment");
        }
        mMenuFragment = fragment;
    }

    @Nullable
    public AwesomeFragment getMenuFragment() {
        if (isAdded()) {
            return (AwesomeFragment) getChildFragmentManager().findFragmentById(R.id.drawer_menu);
        }
        return null;
    }

    public void setMinDrawerMargin(int dp) {
        this.mMinDrawerMargin = dp;
    }

    public void setMaxDrawerWidth(int dp) {
        this.mMaxDrawerWidth = dp;
    }

    public void openMenu() {
        openMenu(() -> {
        });
    }

    public void closeMenu() {
        closeMenu(() -> {
        });
    }

    private void clearPendingDrawerAction() {
        HybridDrawerLayout.DrawerListener listener = mPendingDrawerActionListener;
        mPendingDrawerActionListener = null;
        mPendingDrawerActionCompletion = null;
        if (listener != null && mDrawerLayout != null) {
            mDrawerLayout.removeDrawerListener(listener);
        }
    }

    private void settlePendingDrawerAction() {
        Runnable completion = mPendingDrawerActionCompletion;
        clearPendingDrawerAction();
        if (completion != null) {
            completion.run();
        }
    }

    private void awaitDrawerSettle(@NonNull Runnable completion, boolean expectOpen) {
        settlePendingDrawerAction();
        mPendingDrawerActionCompletion = completion;
        HybridDrawerLayout.DrawerListener listener = new HybridDrawerLayout.SimpleDrawerListener() {
            @Override
            public void onDrawerOpened(@NonNull View drawerView) {
                settlePendingDrawerAction();
            }

            @Override
            public void onDrawerClosed(@NonNull View drawerView) {
                settlePendingDrawerAction();
            }

            @Override
            public void onDrawerStateChanged(int newState) {
                if (newState == HybridDrawerLayout.STATE_IDLE) {
                    boolean openedNow = isMenuOpened();
                    if (openedNow == expectOpen || mDrawerProgress == 0f || mDrawerProgress == 1f) {
                        settlePendingDrawerAction();
                    }
                }
            }
        };
        mPendingDrawerActionListener = listener;
        mDrawerLayout.addDrawerListener(listener);
    }

    public void openMenu(@NonNull Runnable completion) {
        if (mDrawerLayout == null) {
            completion.run();
            return;
        }

        if (mDrawerLayout.isDrawerSettledOpen()) {
            completion.run();
            return;
        }

        awaitDrawerSettle(completion, true);

        scheduleTaskAtStarted(() -> {
            if (mDrawerLayout == null) {
                settlePendingDrawerAction();
                return;
            }
            showMenuFragment();
            mDrawerLayout.setDrawerLockMode(HybridDrawerLayout.LOCK_MODE_UNLOCKED, GravityCompat.START);
            mDrawerLayout.openDrawer(GravityCompat.START);
            if (mDrawerLayout != null && mDrawerLayout.isDrawerSettledOpen()) {
                settlePendingDrawerAction();
            }
        }, this::clearPendingDrawerAction);
    }

    public void closeMenu(@NonNull Runnable completion) {
        if (mDrawerLayout == null) {
            completion.run();
            return;
        }

        if (mDrawerLayout.isDrawerSettledClosed()) {
            completion.run();
            return;
        }

        awaitDrawerSettle(completion, false);

        scheduleTaskAtStarted(() -> {
            if (mDrawerLayout == null) {
                settlePendingDrawerAction();
                return;
            }
            mDrawerLayout.closeDrawer(GravityCompat.START);
            if (mDrawerLayout != null && mDrawerLayout.isDrawerSettledClosed()) {
                settlePendingDrawerAction();
            }
        }, this::clearPendingDrawerAction);
    }

    private void showMenuFragment() {
        if (!isAdded()) {
            return;
        }
        AwesomeFragment menu = getMenuFragment();
        AwesomeFragment content = getContentFragment();

        if (menu == null || content == null) {
            return;
        }

        FragmentManager fragmentManager = getChildFragmentManager();
        if (fragmentManager.isStateSaved()) {
            return;
        }
        fragmentManager.beginTransaction()
                .show(menu)
                .commitNow();
        syncMenuBackdropColor();
        bringDrawerChromeToFront();
    }

    private void hideMenuFragment() {
        if (!isAdded()) {
            return;
        }
        AwesomeFragment menu = getMenuFragment();
        AwesomeFragment content = getContentFragment();

        if (menu == null || content == null) {
            return;
        }

        FragmentManager fragmentManager = getChildFragmentManager();
        if (fragmentManager.isStateSaved()) {
            return;
        }
        fragmentManager.beginTransaction()
                .hide(menu)
                .commitNow();
    }

    private void setupDrawerChromeViews() {
        setupContentLayoutOutline();
        setupContentDimmingView();
        setupMenuGradientOverlayView();
        bringDrawerChromeToFront();
        applyDrawerProgress(mMenuLayout, isMenuOpened() ? 1 : 0);
    }

    private void setupContentLayoutOutline() {
        mContentLayout.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                float radius = mContentCornerRadius * mDrawerProgress;
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
    }

    private void setupContentDimmingView() {
        mContentDimmingView = new View(requireContext());
        mContentDimmingView.setBackgroundColor(Color.BLACK);
        mContentDimmingView.setAlpha(0);
        mContentDimmingView.setClickable(false);
        mContentLayout.addView(mContentDimmingView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
    }

    private void setupMenuGradientOverlayView() {
        boolean isRtl = mDrawerLayout != null && mDrawerLayout.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        GradientDrawable.Orientation orientation = isRtl
                ? GradientDrawable.Orientation.RIGHT_LEFT
                : GradientDrawable.Orientation.LEFT_RIGHT;
        GradientDrawable overlay = new GradientDrawable(orientation, new int[]{
                Color.argb(Math.round(255 * DRAWER_ANIMATION_MENU_OVERLAY_ALPHA * 0.32f), 0, 0, 0),
                Color.argb(Math.round(255 * DRAWER_ANIMATION_MENU_OVERLAY_ALPHA * 0.6f), 0, 0, 0),
                Color.argb(Math.round(255 * DRAWER_ANIMATION_MENU_OVERLAY_ALPHA), 0, 0, 0)
        });

        mMenuGradientOverlayView = new View(requireContext());
        mMenuGradientOverlayView.setBackground(overlay);
        mMenuGradientOverlayView.setAlpha(0);
        mMenuGradientOverlayView.setClickable(false);
        mMenuLayout.addView(mMenuGradientOverlayView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
    }

    private void bringDrawerChromeToFront() {
        if (mMenuGradientOverlayView != null) {
            mMenuGradientOverlayView.bringToFront();
        }
        if (mContentDimmingView != null) {
            mContentDimmingView.bringToFront();
        }
    }

    private void applyDrawerProgress(@NonNull View drawerView, float progress) {
        if (mContentLayout == null || mContentDimmingView == null || mMenuGradientOverlayView == null) {
            return;
        }
        progress = Math.max(0, Math.min(1, progress));
        mDrawerProgress = progress;
        syncMenuBackdropColor();

        boolean drawerOnLeft = mDrawerLayout == null || mDrawerLayout.isStartDrawerOnLeft(drawerView);
        float direction = drawerOnLeft ? 1f : -1f;
        int drawerWidth = drawerView.getWidth();
        drawerView.setTranslationX(direction * drawerWidth * (1 - progress));
        mContentLayout.setTranslationX(direction * drawerWidth * progress);
        mContentLayout.setClipToOutline(progress > 0);
        mContentLayout.setElevation(mContentElevation * progress);
        mContentLayout.invalidateOutline();

        mContentDimmingView.setAlpha(DRAWER_ANIMATION_CONTENT_DIMMING_ALPHA * progress);
        mMenuGradientOverlayView.setAlpha(1 - progress);
    }

    private void syncMenuBackdropColor() {
        if (mDrawerLayout == null || mMenuLayout == null) {
            return;
        }
        int backdropColor = resolveMenuBackgroundColor();
        mDrawerLayout.setBackgroundColor(backdropColor);
        mMenuLayout.setBackgroundColor(backdropColor);
    }

    private int resolveMenuBackgroundColor() {
        AwesomeFragment menu = getPrimaryMenuFragmentForBackdrop();
        if (menu != null) {
            Integer viewColor = resolveOpaqueBackgroundColor(menu.getView());
            if (viewColor != null) {
                return viewColor;
            }
            if (menu.mStyle != null) {
                return menu.mStyle.getScreenBackgroundColor();
            }
        }

        if (mStyle != null) {
            return mStyle.getScreenBackgroundColor();
        }
        return Color.WHITE;
    }

    @Nullable
    private AwesomeFragment getPrimaryMenuFragmentForBackdrop() {
        AwesomeFragment current = getMenuFragment();
        for (int depth = 0; depth < 8 && current != null; depth++) {
            if (current instanceof TabBarFragment) {
                AwesomeFragment selected = ((TabBarFragment) current).getSelectedFragment();
                if (selected == null) {
                    break;
                }
                current = selected;
            } else if (current instanceof StackFragment) {
                AwesomeFragment top = ((StackFragment) current).getTopFragment();
                if (top == null) {
                    break;
                }
                current = top;
            } else {
                break;
            }
        }
        return current;
    }

    @Nullable
    private Integer resolveOpaqueBackgroundColor(@Nullable View rootView) {
        if (rootView == null || rootView.getWidth() <= 0 || rootView.getHeight() <= 0) {
            return null;
        }
        Integer resolved = extractOpaqueColor(rootView);
        View current = rootView;
        for (int depth = 0; depth < 8 && current instanceof ViewGroup; depth++) {
            ViewGroup group = (ViewGroup) current;
            View fullBoundsChild = null;
            for (int index = group.getChildCount() - 1; index >= 0; index--) {
                View child = group.getChildAt(index);
                if (child.getVisibility() != View.VISIBLE || child.getAlpha() < 0.99f) {
                    continue;
                }
                if (child.getLeft() <= 1 && child.getTop() <= 1 &&
                        child.getRight() >= group.getWidth() - 1 &&
                        child.getBottom() >= group.getHeight() - 1) {
                    fullBoundsChild = child;
                    break;
                }
            }
            if (fullBoundsChild == null) {
                break;
            }
            Integer childColor = extractOpaqueColor(fullBoundsChild);
            if (childColor != null) {
                resolved = childColor;
            }
            current = fullBoundsChild;
        }
        return resolved;
    }

    @Nullable
    private Integer extractOpaqueColor(@Nullable View view) {
        if (view == null || view.getVisibility() != View.VISIBLE || view.getAlpha() < 0.99f) {
            return null;
        }
        Drawable background = view.getBackground();
        if (background instanceof ColorDrawable) {
            int color = ((ColorDrawable) background).getColor();
            if (Color.alpha(color) >= 253) {
                return color;
            }
        }
        return null;
    }

    private void maybePerformDrawerGestureHaptic(float progress) {
        if (!mDrawerUserDragging || mDrawerGestureHapticPerformed) {
            return;
        }

        if (Math.abs(progress - mDrawerDragStartProgress) > 0.015f) {
            performDrawerGestureHaptic();
        }
    }

    private void performDrawerGestureHaptic() {
        if (mDrawerLayout == null || mDrawerGestureHapticPerformed) {
            return;
        }

        mDrawerLayout.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        mDrawerGestureHapticPerformed = true;
    }

    public void setDrawerLockMode(final int lockMode) {
        if (mDrawerLayout != null) {
            mDrawerLayout.setDrawerLockMode(lockMode, GravityCompat.START);
        }
    }

    public void setMenuInteractive(boolean enabled) {
        mMenuInteractive = enabled;
        scheduleTaskAtStarted(this::updateMenuGestureState);
    }

    public void updateMenuGestureState() {
        if (mDrawerLayout == null) {
            return;
        }

        boolean drawerVisible = mDrawerProgress > 0 || isMenuOpened();
        boolean canOpenByGesture = isResumed() && isDrawerStackRoot() && mMenuInteractive && isContentStackRoot();
        mDrawerLayout.setOpenGestureEnabled(canOpenByGesture);
        mDrawerLayout.setDrawerLockMode(drawerVisible || canOpenByGesture
                ? HybridDrawerLayout.LOCK_MODE_UNLOCKED
                : HybridDrawerLayout.LOCK_MODE_LOCKED_CLOSED, GravityCompat.START);
    }

    private void requestMenuGestureStateUpdate() {
        updateMenuGestureState();
        HybridDrawerLayout drawerLayout = mDrawerLayout;
        if (drawerLayout != null) {
            drawerLayout.post(() -> {
                if (mDrawerLayout == drawerLayout) {
                    updateMenuGestureState();
                }
            });
        }
    }

    public void toggleMenu() {
        toggleMenu(() -> {
        });
    }

    public void toggleMenu(@NonNull Runnable completion) {
        if (isMenuOpened()) {
            closeMenu(completion);
        } else {
            openMenu(completion);
        }
    }

    public boolean isMenuOpened() {
        if (mDrawerLayout != null) {
            return mDrawerLayout.isDrawerOpen(GravityCompat.START);
        }
        return false;
    }

    public boolean isMenuPrimary() {
        return !(closed || closing);
    }

    private boolean isContentStackRoot() {
        AwesomeFragment content = getCurrentContentFragmentForDrawerGesture();
        return content != null && content.isStackRoot();
    }

    @Nullable
    private AwesomeFragment getCurrentContentFragmentForDrawerGesture() {
        AwesomeFragment content = getContentFragment();
        if (content instanceof TabBarFragment) {
            content = ((TabBarFragment) content).getSelectedFragment();
        }
        if (content instanceof StackFragment) {
            AwesomeFragment top = ((StackFragment) content).getTopFragment();
            return top == null ? content : top;
        }
        return content;
    }

    private boolean isDrawerStackRoot() {
        StackFragment stackFragment = getStackFragment();
        return stackFragment == null || isStackRoot();
    }

}
