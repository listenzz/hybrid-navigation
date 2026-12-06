package com.reactnative.hybridnavigation;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.navigation.androidx.AwesomeFragment;
import com.navigation.androidx.StackFragment;
import com.navigation.androidx.TabBarItem;
import com.navigation.androidx.TransitionAnimation;

public class ReactStackFragment extends StackFragment {

    private final ReactManager reactManager = ReactManager.get();

    @Override
    public void setRootFragment(@NonNull AwesomeFragment fragment) {
        super.setRootFragment(fragment);
        if (fragment instanceof HybridFragment hybridFragment) {
			TabBarItem tabBarItem = hybridFragment.getTabBarItem();
            if (tabBarItem != null) {
                setTabBarItem(tabBarItem);
            }
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        reactManager.watchMemory(this);
    }

    @Override
    protected void pushFragmentSync(AwesomeFragment fragment, @NonNull Runnable completion, @NonNull TransitionAnimation animation) {
        if (fragment instanceof HybridFragment hybridFragment && !hybridFragment.shouldAnimatedTransition()) {
            super.pushFragmentSync(fragment, completion, TransitionAnimation.None);
            return;
        }
        super.pushFragmentSync(fragment, completion, animation);
    }

    @Override
    protected void popToFragmentSync(AwesomeFragment fragment, @NonNull Runnable completion, @NonNull TransitionAnimation animation) {
        if (shouldDisablePopAnimation(getTopFragment(), fragment)) {
            super.popToFragmentSync(fragment, completion, TransitionAnimation.None);
            return;
        }
        super.popToFragmentSync(fragment, completion, animation);
    }

    @Override
    protected void redirectToFragmentSync(@NonNull AwesomeFragment fragment, @NonNull Runnable completion, @NonNull TransitionAnimation animation, @Nullable AwesomeFragment from) {
        if (fragment instanceof HybridFragment hybridFragment && !hybridFragment.shouldAnimatedTransition()) {
            super.redirectToFragmentSync(fragment, completion, TransitionAnimation.None, from);
            return;
        }
        super.redirectToFragmentSync(fragment, completion, animation, from);
    }

    private boolean shouldDisablePopAnimation(@Nullable AwesomeFragment topFragment, @Nullable AwesomeFragment targetFragment) {
        if (topFragment instanceof HybridFragment topHybrid && !topHybrid.getOptions().getBoolean("animatedTransition", true)) {
            return true;
        }
        if (targetFragment != null) {
            HybridFragment targetPrimary = targetFragment instanceof HybridFragment hf
                    ? hf
                    : reactManager.primaryFragment(targetFragment);
            if (targetPrimary != null) {
                OrientationCoordinator coordinator = targetPrimary.getOrientationCoordinator();
                if (coordinator != null && coordinator.requiresOrientationChange(targetPrimary)) {
                    return true;
                }
            }
        }
        return false;
    }
}
