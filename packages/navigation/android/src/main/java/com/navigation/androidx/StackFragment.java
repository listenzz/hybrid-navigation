package com.navigation.androidx;

import com.reactnative.hybridnavigation.R;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.lifecycle.Lifecycle;

import java.util.ArrayList;
import java.util.List;

public class StackFragment extends AwesomeFragment {

    private static final class ExternalCallerRecord {
        final String sceneId;
        final int requestCode;

        ExternalCallerRecord(@NonNull String sceneId, int requestCode) {
            this.sceneId = sceneId;
            this.requestCode = requestCode;
        }
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        FragmentManager fragmentManager = getChildFragmentManager();
        fragmentManager.addOnBackStackChangedListener(new FragmentManager.OnBackStackChangedListener() {
            @Override
            public void onBackStackChanged() {
                setNeedsStatusBarAppearanceUpdate();
                setNeedsNavigationBarAppearanceUpdate();
                setNeedsLayoutInDisplayCutoutModeUpdate();
                DrawerFragment drawerFragment = getDrawerFragment();
                if (drawerFragment != null) {
                    drawerFragment.updateMenuGestureState();
                }
                setNeedsBackPressedCallbackUpdate();
            }
        });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.nav_fragment_navigation, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (savedInstanceState != null) {
            return;
        }

        if (mRootFragment == null) {
            throw new IllegalArgumentException("Must specify rootFragment by `setRootFragment`.");
        }

        FragmentHelper.addFragmentToBackStack(getChildFragmentManager(), R.id.navigation_content, mRootFragment, TransitionAnimation.None);
        getChildFragmentManager().executePendingTransactions();
        mRootFragment = null;
    }

    @Override
    public boolean isLeafAwesomeFragment() {
        return false;
    }

    @Nullable
    @Override
    protected AwesomeFragment childFragmentForAppearance() {
        return getTopFragment();
    }

    @Override
    protected boolean onBackPressed() {
        AwesomeFragment topFragment = getTopFragment();
        if (topFragment != null && !topFragment.isBackInteractive()) {
            return true;
        }

        FragmentManager fragmentManager = getChildFragmentManager();
        int count = fragmentManager.getBackStackEntryCount();
        if (count > 1) {
            popFragment();
            return true;
        }
        return super.onBackPressed();
    }

    @Override
    public boolean canConsumeBackPressed() {
        if (!isAdded()) {
            return false;
        }

        FragmentManager fragmentManager = getChildFragmentManager();
        if (fragmentManager.getBackStackEntryCount() > 1) {
            return true;
        }

        AwesomeFragment topFragment = getTopFragment();
        return topFragment != null && topFragment.canConsumeBackPressed();
    }

    private AwesomeFragment mRootFragment;

    public void setRootFragment(@NonNull AwesomeFragment fragment) {
        if (isAdded()) {
            throw new IllegalStateException("StackFragment is at added state，can not `setRootFragment` any more.");
        }
        mRootFragment = fragment;
    }

    @Nullable
    public AwesomeFragment getRootFragment() {
        if (isAdded()) {
            FragmentManager fragmentManager = getChildFragmentManager();
            int count = fragmentManager.getBackStackEntryCount();
            if (count > 0) {
                FragmentManager.BackStackEntry backStackEntry = fragmentManager.getBackStackEntryAt(0);
                Fragment found = fragmentManager.findFragmentByTag(backStackEntry.getName());
                return found instanceof AwesomeFragment awesomeFragment ? awesomeFragment : null;
            }
        }
        return mRootFragment;
    }

    public void pushFragment(@NonNull AwesomeFragment fragment) {
        scheduleTaskAtStarted(() -> pushFragmentSync(fragment, () -> {
        }, TransitionAnimation.Push));
    }

    public void pushFragment(@NonNull AwesomeFragment fragment, @NonNull Runnable completion) {
        scheduleTaskAtStarted(() -> pushFragmentSync(fragment, completion, TransitionAnimation.Push));
    }

    public void pushFragment(@NonNull AwesomeFragment fragment, @NonNull Runnable completion, @NonNull TransitionAnimation animation) {
        scheduleTaskAtStarted(() -> pushFragmentSync(fragment, completion, animation));
    }

    protected void pushFragmentSync(AwesomeFragment fragment, @NonNull Runnable completion, @NonNull TransitionAnimation animation) {
        FragmentManager fragmentManager = getChildFragmentManager();
        FragmentHelper.addFragmentToBackStack(fragmentManager, R.id.navigation_content, fragment, animation);
        fragmentManager.executePendingTransactions();
        completion.run();
    }

    public void popToFragment(@NonNull AwesomeFragment fragment) {
        scheduleTaskAtStarted(() -> popToFragmentSync(fragment, () -> {
        }, TransitionAnimation.Push));
    }

    public void popToFragment(@NonNull AwesomeFragment fragment, @NonNull Runnable completion) {
        scheduleTaskAtStarted(() -> popToFragmentSync(fragment, completion, TransitionAnimation.Push));
    }

    public void popToFragment(@NonNull AwesomeFragment fragment, @NonNull Runnable completion, @NonNull TransitionAnimation animation) {
        scheduleTaskAtStarted(() -> popToFragmentSync(fragment, completion, animation));
    }

    protected void popToFragmentSync(AwesomeFragment fragment, @NonNull Runnable completion, @NonNull TransitionAnimation animation) {
        if (SystemUI.isImeVisible(getWindow())) {
            SystemUI.hideIme(getWindow());
        }

        AwesomeFragment topFragment = getTopFragment();
        if (topFragment == null || topFragment == fragment || !fragment.isAdded()
                || fragment.getParentFragment() != this || FragmentHelper.getIndexAtBackStack(fragment) < 0) {
            completion.run();
            return;
        }

        FragmentManager fragmentManager = getChildFragmentManager();
        int targetIndex = FragmentHelper.getIndexAtBackStack(fragment);
        if (targetIndex < 0) {
            completion.run();
            return;
        }
        AwesomeFragment pushedFromTarget = FragmentHelper.getFragmentAfter(fragment);
        int requestCode = pushedFromTarget != null ? pushedFromTarget.getRequestCode() : topFragment.getRequestCode();
        String pushCallerSceneId = pushedFromTarget != null ? pushedFromTarget.getPushCallerSceneId() : topFragment.getPushCallerSceneId();
        AwesomeFragment prePopResolved = FragmentHelper.resolveResultFragment(topFragment);
        List<ExternalCallerRecord> cancelledCallers = collectExternalCallersAbove(fragmentManager, targetIndex + 1);
        topFragment.setAnimation(animation);
        fragment.setAnimation(animation);
        fragmentManager.beginTransaction()
                .setMaxLifecycle(topFragment, Lifecycle.State.STARTED)
                .commitNow();
        boolean popped = fragmentManager.popBackStackImmediate(fragment.getSceneId(), 0);
        if (popped && fragment.isAdded() && isResumed() && fragment.getLifecycle().getCurrentState() != Lifecycle.State.RESUMED) {
            fragmentManager.beginTransaction()
                    .setMaxLifecycle(fragment, Lifecycle.State.RESUMED)
                    .commitNow();
        }

        if (popped) {
            AwesomeFragment resultFragment = topFragment.hasLocalResult() ? topFragment : prePopResolved;
            AwesomeFragment resultTarget = null;
            if (pushCallerSceneId != null && !pushCallerSceneId.isEmpty() && getActivity() != null) {
                resultTarget = FragmentHelper.findAwesomeFragment(getActivity().getSupportFragmentManager(), pushCallerSceneId);
            }
            if (resultTarget != null && resultTarget.isAdded()) {
                resultTarget.onFragmentResult(requestCode, resultFragment.getResultCode(), resultFragment.getResultData());
            } else if (fragment.isAdded()) {
                fragment.onFragmentResult(requestCode, resultFragment.getResultCode(), resultFragment.getResultData());
            }
            dispatchCancelledExternalCallers(cancelledCallers);
        }
        completion.run();
    }

    private List<ExternalCallerRecord> collectExternalCallersAbove(@NonNull FragmentManager fragmentManager, int exclusiveIndex) {
        List<ExternalCallerRecord> callers = new ArrayList<>();
        int count = fragmentManager.getBackStackEntryCount();
        for (int i = count - 1; i > exclusiveIndex; i--) {
            FragmentManager.BackStackEntry entry = fragmentManager.getBackStackEntryAt(i);
            Fragment found = fragmentManager.findFragmentByTag(entry.getName());
            if (found instanceof AwesomeFragment popped) {
                String callerSceneId = popped.getPushCallerSceneId();
                int reqCode = popped.getRequestCode();
                if (callerSceneId != null && !callerSceneId.isEmpty() && reqCode != 0) {
                    callers.add(new ExternalCallerRecord(callerSceneId, reqCode));
                }
            }
        }
        return callers;
    }

    private void dispatchCancelledExternalCallers(@NonNull List<ExternalCallerRecord> callers) {
        if (callers.isEmpty() || getActivity() == null) {
            return;
        }
        FragmentManager rootFm = getActivity().getSupportFragmentManager();
        for (ExternalCallerRecord record : callers) {
            AwesomeFragment caller = FragmentHelper.findAwesomeFragment(rootFm, record.sceneId);
            if (caller != null && caller.isAdded()) {
                caller.onFragmentResult(record.requestCode, 0, null);
            }
        }
    }

    public void popFragment() {
        scheduleTaskAtStarted(() -> popFragmentSync(() -> {
        }, TransitionAnimation.Push));
    }

    public void popFragment(@NonNull Runnable completion) {
        scheduleTaskAtStarted(() -> popFragmentSync(completion, TransitionAnimation.Push));
    }

    public void popFragment(@NonNull Runnable completion, @NonNull TransitionAnimation animation) {
        scheduleTaskAtStarted(() -> popFragmentSync(completion, animation));
    }

    protected void popFragmentSync(@NonNull Runnable completion, @NonNull TransitionAnimation animation) {
        AwesomeFragment topFragment = getTopFragment();
        if (topFragment == null) {
            completion.run();
            return;
        }

        AwesomeFragment precursor = FragmentHelper.getFragmentBefore(topFragment);
        if (precursor == null) {
            completion.run();
            return;
        }

        popToFragmentSync(precursor, completion, animation);
    }

    public void popToRootFragment() {
        scheduleTaskAtStarted(() -> popToRootFragmentSync(() -> {
        }, TransitionAnimation.Push));
    }

    public void popToRootFragment(@NonNull Runnable completion) {
        scheduleTaskAtStarted(() -> popToRootFragmentSync(completion, TransitionAnimation.Push));
    }

    public void popToRootFragment(@NonNull Runnable completion, @NonNull TransitionAnimation animation) {
        scheduleTaskAtStarted(() -> popToRootFragmentSync(completion, animation));
    }

    protected void popToRootFragmentSync(@NonNull Runnable completion, @NonNull TransitionAnimation animation) {
        AwesomeFragment rootFragment = getRootFragment();
        if (rootFragment == null) {
            completion.run();
            return;
        }
        popToFragmentSync(rootFragment, completion, animation);
    }

    @Nullable
    private AwesomeFragment mRedirectPrecursor;

    boolean isRedirectPrecursor(@NonNull AwesomeFragment fragment) {
        return mRedirectPrecursor == fragment;
    }

    public void redirectToFragment(@NonNull AwesomeFragment fragment) {
        scheduleTaskAtStarted(() -> redirectToFragmentSync(fragment, () -> {
        }, TransitionAnimation.Redirect, null));
    }

    public void redirectToFragment(@NonNull AwesomeFragment fragment, @NonNull Runnable completion) {
        scheduleTaskAtStarted(() -> redirectToFragmentSync(fragment, completion, TransitionAnimation.Redirect, null));
    }

    public void redirectToFragment(@NonNull AwesomeFragment fragment, @NonNull Runnable completion, @NonNull TransitionAnimation animation) {
        scheduleTaskAtStarted(() -> redirectToFragmentSync(fragment, completion, animation, null));
    }

    public void redirectToFragment(@NonNull AwesomeFragment fragment, @NonNull Runnable completion, @NonNull TransitionAnimation animation, @NonNull AwesomeFragment from) {
        scheduleTaskAtStarted(() -> redirectToFragmentSync(fragment, completion, animation, from));
    }

    protected void redirectToFragmentSync(@NonNull AwesomeFragment fragment, @NonNull Runnable completion, @NonNull TransitionAnimation animation, @Nullable AwesomeFragment from) {
        AwesomeFragment topFragment = getTopFragment();
        if (topFragment == null) {
            completion.run();
            return;
        }

        if (SystemUI.isImeVisible(getWindow())) {
            SystemUI.hideIme(getWindow());
        }

        AwesomeFragment target = from != null ? from : topFragment;
        int targetIndex = target.getParentFragment() == this ? FragmentHelper.getIndexAtBackStack(target) : -1;
        if (targetIndex < 0) {
            // Without an entry to pop (e.g. an embedded screen), the visual operation is a push.
            TransitionAnimation pushAnimation = animation == TransitionAnimation.Redirect ? TransitionAnimation.Push : animation;
            pushFragmentSync(fragment, completion, pushAnimation);
            return;
        }

        if (fragment.getRequestCode() == 0 && target.getRequestCode() != 0) {
            fragment.setRequestCode(target.getRequestCode());
        }
        if (fragment.getPushCallerSceneId() == null && target.getPushCallerSceneId() != null) {
            fragment.setPushCallerSceneId(target.getPushCallerSceneId());
        }

        topFragment.setAnimation(animation);
        AwesomeFragment precursor = FragmentHelper.getFragmentBefore(target);
        FragmentManager fragmentManager = getChildFragmentManager();
        List<ExternalCallerRecord> cancelledCallers = collectExternalCallersAbove(fragmentManager, targetIndex);
        FragmentTransaction lifecycle = fragmentManager.beginTransaction()
                .setMaxLifecycle(topFragment, Lifecycle.State.STARTED);
        if (precursor != null) {
            lifecycle.setMaxLifecycle(precursor, Lifecycle.State.RESUMED);
        }
        mRedirectPrecursor = precursor;
        try {
            // The replacement must record RESUMED as the state to restore when popped.
            lifecycle.commitNow();
            // Batch the visual operations so the outgoing view can slide under the incoming one.
            fragmentManager.popBackStack(target.getSceneId(), FragmentManager.POP_BACK_STACK_INCLUSIVE);
            FragmentHelper.addFragmentToBackStack(fragmentManager, R.id.navigation_content, fragment, animation, precursor);
            fragmentManager.executePendingTransactions();
        } finally {
            mRedirectPrecursor = null;
        }

        dispatchCancelledExternalCallers(cancelledCallers);
        completion.run();
    }

    @Nullable
    public AwesomeFragment getTopFragment() {
        if (isAdded()) {
            Fragment found = getChildFragmentManager().findFragmentById(R.id.navigation_content);
            return found instanceof AwesomeFragment awesomeFragment ? awesomeFragment : null;
        }
        return null;
    }

}
