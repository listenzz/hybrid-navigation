package com.navigation.androidx;

import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.lifecycle.Lifecycle;

public abstract class AwesomeActivity extends AppCompatActivity implements PresentableActivity {

    public static final String TAG = "Navigation";

    private final LifecycleDelegate mLifecycleDelegate = new LifecycleDelegate(this);

    private Style mStyle;
    private final OnBackPressedCallback mNavigationBackCallback = new OnBackPressedCallback(true) {
        @Override
        public void handleOnBackPressed() {
            performNavigationBackPressed();
            updateBackPressedCallbackState();
        }
    };

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        SystemUI.enableEdgeToEdge(getWindow());
        super.onCreate(savedInstanceState);
        mStyle = new Style(this);
        onCustomStyle(mStyle);
        getSupportFragmentManager().addOnBackStackChangedListener(this::updateBackPressedCallbackState);
        getOnBackPressedDispatcher().addCallback(this, mNavigationBackCallback);
        updateBackPressedCallbackState();
    }

    @Override
    @Nullable
    public Style getStyle() {
        return mStyle;
    }

    protected void onCustomStyle(@NonNull Style style) {

    }

    protected void performNavigationBackPressed() {
        FragmentManager fragmentManager = getSupportFragmentManager();
        int count = fragmentManager.getBackStackEntryCount();
        if (count > 0) {
            FragmentManager.BackStackEntry entry = fragmentManager.getBackStackEntryAt(count - 1);
            AwesomeFragment fragment = (AwesomeFragment) fragmentManager.findFragmentByTag(entry.getName());
            if (fragment == null || !fragment.isAdded()) {
                return;
            }

            if (fragment.dispatchBackPressed()) {
                return;
            }

            dismissFragment(fragment);
            return;
        }

        AwesomeFragment root = getRootActivityFragment();
        if (root == null || !root.isAdded()) {
            finishWithoutBackIntercept();
            return;
        }

        if (root.dispatchBackPressed()) {
            return;
        }

        if (handleBackPressed()) {
            return;
        }

        ActivityCompat.finishAfterTransition(this);
    }

    protected void finishWithoutBackIntercept() {
        boolean wasEnabled = mNavigationBackCallback.isEnabled();
        mNavigationBackCallback.setEnabled(false);
        try {
            getOnBackPressedDispatcher().onBackPressed();
        } finally {
            mNavigationBackCallback.setEnabled(wasEnabled);
        }
    }

    protected void setNavigationBackCallbackEnabled(boolean enabled) {
        mNavigationBackCallback.setEnabled(enabled);
    }

    protected boolean handleBackPressed() {
        return false;
    }

    protected boolean isPredictiveBackToHomeEnabled() {
        return false;
    }

    public boolean hasNavigationBackTarget() {
        FragmentManager fragmentManager = getSupportFragmentManager();
        int count = fragmentManager.getBackStackEntryCount();
        if (count > 0) {
            return true;
        }
        AwesomeFragment root = getRootActivityFragment();
        return root != null && root.canConsumeBackPressed();
    }

    @Nullable
    protected AwesomeFragment getRootActivityFragment() {
        FragmentManager fragmentManager = getSupportFragmentManager();
        for (AwesomeFragment fragment : FragmentHelper.getFragments(fragmentManager)) {
            if (FragmentHelper.getIndexAtBackStack(fragment) == -1) {
                return fragment;
            }
        }
        Fragment content = fragmentManager.findFragmentById(android.R.id.content);
        return content instanceof AwesomeFragment awesomeFragment ? awesomeFragment : null;
    }

    public void updateBackPressedCallbackState() {
        mNavigationBackCallback.setEnabled(hasNavigationBackTarget() || !isPredictiveBackToHomeEnabled());
    }

    @Override
    public void setActivityRootFragment(@NonNull final AwesomeFragment rootFragment) {
        if (isFinishing()) {
            return;
        }

        if (isStateSaved()) {
            scheduleTaskAtStarted(() -> setActivityRootFragmentSync(rootFragment));
            return;
        }
        setActivityRootFragmentSync(rootFragment);
    }

    public boolean isStateSaved() {
        return getSupportFragmentManager().isStateSaved();
    }

    protected void setActivityRootFragmentSync(AwesomeFragment fragment) {
        clearFragmentsSync();
        FragmentHelper.markContainerId(fragment, android.R.id.content);
        FragmentManager fragmentManager = getSupportFragmentManager();
        FragmentTransaction transaction = fragmentManager.beginTransaction();
        transaction.setReorderingAllowed(true);
        transaction.setTransition(FragmentTransaction.TRANSIT_FRAGMENT_OPEN);
        fragment.setAnimation(TransitionAnimation.None);
        transaction.add(android.R.id.content, fragment, fragment.getSceneId());
        transaction.commit();
        getWindow().setBackgroundDrawable(null);
        updateBackPressedCallbackState();
    }

    public void clearFragments() {
        scheduleTaskAtStarted(this::clearFragmentsSync);
    }

    protected void clearFragmentsSync() {
        FragmentManager fragmentManager = getSupportFragmentManager();
        int count = fragmentManager.getBackStackEntryCount();
        AwesomeFragment rootFragment = getRootActivityFragment();
        if (count == 0 && rootFragment == null) {
            return;
        }

        getWindow().setBackgroundDrawable(new ColorDrawable(mStyle.getScreenBackgroundColor()));
        if (count > 0) {
            String firstPresented = fragmentManager.getBackStackEntryAt(0).getName();
            String top = fragmentManager.getBackStackEntryAt(count - 1).getName();
            AwesomeFragment firstPresentedFragment = (AwesomeFragment) fragmentManager.findFragmentByTag(firstPresented);
            AwesomeFragment topFragment = (AwesomeFragment) fragmentManager.findFragmentByTag(top);

            if (topFragment != null) {
                topFragment.setAnimation(TransitionAnimation.Fade);
                fragmentManager.beginTransaction().setMaxLifecycle(topFragment, Lifecycle.State.STARTED).commit();
            }

            if (firstPresentedFragment != null) {
                firstPresentedFragment.setAnimation(TransitionAnimation.Fade);
                fragmentManager.popBackStack(firstPresented, FragmentManager.POP_BACK_STACK_INCLUSIVE);
            }
        }

        if (rootFragment != null) {
            rootFragment.setAnimation(TransitionAnimation.Fade);
            fragmentManager.beginTransaction()
                    .setMaxLifecycle(rootFragment, Lifecycle.State.STARTED)
                    .remove(rootFragment)
                    .commit();
        }
        updateBackPressedCallbackState();
    }

    public void presentFragment(@NonNull AwesomeFragment fragment) {
        presentFragment(fragment, () -> {
        });
    }

    public void presentFragment(@NonNull AwesomeFragment fragment, @NonNull Runnable completion) {
        presentFragment(fragment, completion, TransitionAnimation.Present);
    }

    @Override
    public void presentFragment(@NonNull AwesomeFragment fragment, @NonNull Runnable completion, @NonNull TransitionAnimation animation) {
        scheduleTaskAtStarted(() -> presentFragmentSync(fragment, completion, animation));
    }

    private void presentFragmentSync(AwesomeFragment fragment, @NonNull Runnable completion, @NonNull TransitionAnimation animation) {
        FragmentManager fragmentManager = getSupportFragmentManager();
        FragmentHelper.handlePresentFragment(fragmentManager, android.R.id.content, fragment, animation);
        completion.run();
    }

    public void dismissFragment(@NonNull AwesomeFragment fragment) {
        if (fragment.getPresentationStyle() == PresentationStyle.OverFullScreen) {
            dismissFragment(fragment, () -> {}, fragment.getAnimation());
        } else {
            dismissFragment(fragment, () -> {
            });
        }
    }

    public void dismissFragment(@NonNull AwesomeFragment fragment, @NonNull Runnable completion) {
        dismissFragment(fragment, completion, TransitionAnimation.Present);
    }

    @Override
    public void dismissFragment(@NonNull AwesomeFragment fragment, @NonNull Runnable completion, @NonNull TransitionAnimation animation) {
        if (fragment.getParentFragmentManager() == getSupportFragmentManager()) {
            scheduleTaskAtStarted(() -> dismissFragmentSync(fragment, completion, animation));
            return;
        }
        fragment.dismissFragment(completion);
    }

    private void dismissFragmentSync(AwesomeFragment fragment, @NonNull Runnable completion, @NonNull TransitionAnimation animation) {
        if (SystemUI.isImeVisible(getWindow())) {
            SystemUI.hideIme(getWindow());
        }

        AwesomeFragment presented = getPresentedFragment(fragment);
        if (presented != null) {
            FragmentHelper.handleDismissFragment(fragment, presented, null, animation);
            completion.run();
            return;
        }

        AwesomeFragment presenting = getPresentingFragment(fragment);
        if (presenting != null) {
            FragmentHelper.handleDismissFragment(presenting, fragment, fragment, animation);
            completion.run();
            return;
        }

        completion.run();
    }

    @Override
    public AwesomeFragment getPresentedFragment(@NonNull AwesomeFragment fragment) {
        if (FragmentHelper.getIndexAtBackStack(fragment) == -1 && fragment == getRootActivityFragment()) {
            FragmentManager fragmentManager = getSupportFragmentManager();
            if (fragmentManager.getBackStackEntryCount() > 0) {
                FragmentManager.BackStackEntry first = fragmentManager.getBackStackEntryAt(0);
                AwesomeFragment presented = (AwesomeFragment) fragmentManager.findFragmentByTag(first.getName());
                if (presented != null && presented.isAdded()) {
                    return presented;
                }
            }
            return null;
        }
        return FragmentHelper.getFragmentAfter(fragment);
    }

    @Override
    public AwesomeFragment getPresentingFragment(@NonNull AwesomeFragment fragment) {
        if (FragmentHelper.getIndexAtBackStack(fragment) == 0) {
            return getRootActivityFragment();
        }
        return FragmentHelper.getFragmentBefore(fragment);
    }

    public void scheduleTaskAtStarted(Runnable runnable) {
        mLifecycleDelegate.scheduleTaskAtStarted(runnable);
    }

    public void scheduleTaskAtStarted(@NonNull Runnable runnable, @Nullable Runnable onCancelled) {
        mLifecycleDelegate.scheduleTaskAtStarted(runnable, onCancelled);
    }

}
