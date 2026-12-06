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

import java.util.ArrayList;
import java.util.List;

public abstract class AwesomeActivity extends AppCompatActivity implements PresentableActivity {

    public static final String TAG = "Navigation";

    private final LifecycleDelegate mLifecycleDelegate = new LifecycleDelegate(this);

    private Style mStyle;
    private int mClearFragmentsGeneration;
    private boolean mPendingClearFragments;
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
        mStyle = new Style(this);
        onCustomStyle(mStyle);
        super.onCreate(savedInstanceState);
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
            Fragment found = fragmentManager.findFragmentByTag(entry.getName());
            if (!(found instanceof AwesomeFragment fragment) || !fragment.isAdded()) {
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

    public boolean hasPendingClearFragments() {
        return mPendingClearFragments;
    }

    @Override
    public void setActivityRootFragment(@NonNull final AwesomeFragment rootFragment) {
        if (isFinishing() || isDestroyed()) {
            return;
        }

        mPendingClearFragments = false;
        mClearFragmentsGeneration++;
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
        if (isFinishing() || isDestroyed()) {
            return;
        }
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
        if (isFinishing() || isDestroyed()) {
            return;
        }
        if (isStateSaved()) {
            mPendingClearFragments = true;
            final int clearGeneration = ++mClearFragmentsGeneration;
            scheduleTaskAtStarted(() -> {
                if (clearGeneration != mClearFragmentsGeneration) {
                    return;
                }
                clearFragmentsSync();
            });
            return;
        }
        clearFragmentsSync();
    }

    protected void clearFragmentsSync() {
        mPendingClearFragments = false;
        mClearFragmentsGeneration++;
        FragmentManager fragmentManager = getSupportFragmentManager();
        if (fragmentManager.isDestroyed()) {
            return;
        }
        fragmentManager.executePendingTransactions();
        int count = fragmentManager.getBackStackEntryCount();
        List<AwesomeFragment> fragments = FragmentHelper.getFragments(fragmentManager);
        if (count == 0 && fragments.isEmpty()) {
            return;
        }

        if (mStyle != null) {
            getWindow().setBackgroundDrawable(new ColorDrawable(mStyle.getScreenBackgroundColor()));
        }

        List<AwesomeFragment> nonBackStackFragments = new ArrayList<>();
        for (AwesomeFragment fragment : fragments) {
            if (FragmentHelper.getIndexAtBackStack(fragment) == -1) {
                nonBackStackFragments.add(fragment);
            }
        }

        if (count > 0) {
            String top = fragmentManager.getBackStackEntryAt(count - 1).getName();
            Fragment topFound = fragmentManager.findFragmentByTag(top);
            if (topFound instanceof AwesomeFragment topFragment && topFragment.isAdded()) {
                topFragment.setAnimation(TransitionAnimation.Fade);
                fragmentManager.beginTransaction().setMaxLifecycle(topFragment, Lifecycle.State.STARTED).commitNow();
            }
            fragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE);
        }

        if (!nonBackStackFragments.isEmpty()) {
            FragmentTransaction tx = fragmentManager.beginTransaction();
            tx.setReorderingAllowed(true);
            for (AwesomeFragment rootFragment : nonBackStackFragments) {
                if (rootFragment.isAdded()) {
                    rootFragment.setAnimation(TransitionAnimation.Fade);
                    tx.setMaxLifecycle(rootFragment, Lifecycle.State.STARTED);
                    tx.remove(rootFragment);
                }
            }
            tx.commit();
        }

        fragmentManager.executePendingTransactions();

        List<AwesomeFragment> leftovers = FragmentHelper.getFragments(fragmentManager);
        if (!leftovers.isEmpty()) {
            FragmentTransaction cleanupTx = fragmentManager.beginTransaction();
            cleanupTx.setReorderingAllowed(true);
            for (AwesomeFragment leftover : leftovers) {
                if (leftover.isAdded()) {
                    cleanupTx.setMaxLifecycle(leftover, Lifecycle.State.STARTED);
                    cleanupTx.remove(leftover);
                }
            }
            cleanupTx.commitNow();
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

    @NonNull
    protected TransitionAnimation resolveDismissAnimation(@NonNull AwesomeFragment dismissedTarget, @Nullable AwesomeFragment revealedTarget) {
        if (dismissedTarget.getPresentationStyle() == PresentationStyle.OverFullScreen) {
            return dismissedTarget.getAnimation();
        }
        return TransitionAnimation.Present;
    }

    public void dismissFragment(@NonNull AwesomeFragment fragment) {
        AwesomeFragment above = getPresentedFragment(fragment);
        AwesomeFragment target = above != null ? above : fragment;
        AwesomeFragment revealed = above != null ? fragment : getPresentingFragment(fragment);
        dismissFragment(fragment, () -> {}, resolveDismissAnimation(target, revealed));
    }

    public void dismissFragment(@NonNull AwesomeFragment fragment, @NonNull Runnable completion) {
        dismissFragment(fragment, completion, TransitionAnimation.Present);
    }

    @Override
    public void dismissFragment(@NonNull AwesomeFragment fragment, @NonNull Runnable completion, @NonNull TransitionAnimation animation) {
        if (!fragment.isAdded()) {
            completion.run();
            return;
        }
        if (fragment.getParentFragmentManager() == getSupportFragmentManager()) {
            scheduleTaskAtStarted(() -> dismissFragmentSync(fragment, completion, animation));
            return;
        }
        fragment.dismissFragment(completion, animation);
    }

    private void dismissFragmentSync(AwesomeFragment fragment, @NonNull Runnable completion, @NonNull TransitionAnimation animation) {
        if (!fragment.isAdded()) {
            completion.run();
            return;
        }
        if (SystemUI.isImeVisible(getWindow())) {
            SystemUI.hideIme(getWindow());
        }

        AwesomeFragment presented = getPresentedFragment(fragment);
        if (presented != null) {
            FragmentHelper.handleDismissFragment(fragment, presented, null, animation, completion);
            return;
        }

        AwesomeFragment presenting = getPresentingFragment(fragment);
        if (presenting != null) {
            FragmentHelper.handleDismissFragment(presenting, fragment, fragment, animation, completion);
            return;
        }

        completion.run();
    }

    @Override
    public AwesomeFragment getPresentedFragment(@NonNull AwesomeFragment fragment) {
        if (!fragment.isAdded()) {
            return null;
        }
        if (FragmentHelper.getIndexAtBackStack(fragment) == -1 && fragment == getRootActivityFragment()) {
            FragmentManager fragmentManager = getSupportFragmentManager();
            if (fragmentManager.getBackStackEntryCount() > 0) {
                FragmentManager.BackStackEntry first = fragmentManager.getBackStackEntryAt(0);
                Fragment found = fragmentManager.findFragmentByTag(first.getName());
                if (found instanceof AwesomeFragment presented && presented.isAdded()) {
                    return presented;
                }
            }
            return null;
        }
        return FragmentHelper.getFragmentAfter(fragment);
    }

    @Override
    public AwesomeFragment getPresentingFragment(@NonNull AwesomeFragment fragment) {
        if (!fragment.isAdded()) {
            return null;
        }
        if (FragmentHelper.getIndexAtBackStack(fragment) == 0) {
            return getRootActivityFragment();
        }
        return FragmentHelper.getFragmentBefore(fragment);
    }

    @NonNull
    public Runnable scheduleTaskAtStarted(Runnable runnable) {
        return mLifecycleDelegate.scheduleTaskAtStarted(runnable);
    }

    @NonNull
    public Runnable scheduleTaskAtStarted(@NonNull Runnable runnable, @Nullable Runnable onCancelled) {
        return mLifecycleDelegate.scheduleTaskAtStarted(runnable, onCancelled);
    }

}
