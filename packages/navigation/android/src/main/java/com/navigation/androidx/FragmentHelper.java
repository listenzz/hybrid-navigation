package com.navigation.androidx;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.lifecycle.Lifecycle;

import java.util.ArrayList;
import java.util.List;

public class FragmentHelper {

    private static final String TAG = "Navigation";

    @NonNull
    public static Bundle getArguments(@NonNull Fragment fragment) {
        Bundle args = fragment.getArguments();
        if (args == null) {
            args = new Bundle();
        }
        return args;
    }

    public static void addFragmentToBackStack(@NonNull FragmentManager fragmentManager, int containerId, @NonNull AwesomeFragment fragment, @NonNull TransitionAnimation animation) {
        if (fragmentManager.isDestroyed()) {
            return;
        }
        AwesomeFragment topFragment = (AwesomeFragment) fragmentManager.findFragmentById(containerId);
        addFragmentToBackStack(fragmentManager, containerId, fragment, animation, topFragment);
    }

    public static void markContainerId(@NonNull AwesomeFragment fragment, int containerId) {
        Bundle args = getArguments(fragment);
        args.putInt(AwesomeFragment.ARGS_CONTAINER_ID, containerId);
        if (!fragment.isStateSaved()) {
            fragment.setArguments(args);
        }
    }

    static void addFragmentToBackStack(@NonNull FragmentManager fragmentManager, int containerId,
                                       @NonNull AwesomeFragment fragment, @NonNull TransitionAnimation animation,
                                       @Nullable AwesomeFragment predecessor) {
        markContainerId(fragment, containerId);
        FragmentTransaction transaction = fragmentManager.beginTransaction();
        transaction.setReorderingAllowed(true);
        transaction.setTransition(FragmentTransaction.TRANSIT_FRAGMENT_OPEN);
        if (predecessor != null && predecessor.isAdded()) {
            predecessor.setAnimation(animation);
            transaction.setMaxLifecycle(predecessor, Lifecycle.State.STARTED);
            transaction.hide(predecessor);
        }
        fragment.setAnimation(animation);

        transaction.add(containerId, fragment, fragment.getSceneId());
        transaction.addToBackStack(fragment.getSceneId());
        transaction.commit();
    }

    public static void addFragment(@NonNull FragmentManager fragmentManager, int containerId, @NonNull AwesomeFragment fragment, @NonNull Lifecycle.State maxLifecycle) {
        addFragment(fragmentManager, containerId, fragment, maxLifecycle, true);
    }

    public static void addFragment(@NonNull FragmentManager fragmentManager, int containerId, @NonNull AwesomeFragment fragment, @NonNull Lifecycle.State maxLifecycle, boolean primary) {
        markContainerId(fragment, containerId);
        FragmentTransaction transaction = fragmentManager.beginTransaction();
        transaction.add(containerId, fragment, fragment.getSceneId());
        if (primary) {
            transaction.setPrimaryNavigationFragment(fragment); // primary
        }
        transaction.setMaxLifecycle(fragment, maxLifecycle);
        transaction.commit();
    }

    @NonNull
    public static List<AwesomeFragment> getFragments(@NonNull FragmentManager fragmentManager) {
        List<AwesomeFragment> children = new ArrayList<>();
        List<Fragment> fragments = fragmentManager.getFragments();
        for (int i = 0, size = fragments.size(); i < size; i++) {
            Fragment fragment = fragments.get(i);
            if (fragment instanceof AwesomeFragment && fragment.isAdded()) {
                children.add((AwesomeFragment) fragment);
            }
        }
        return children;
    }



    @Nullable
    public static AwesomeFragment getFragmentAfter(@NonNull AwesomeFragment fragment) {
        if (!fragment.isAdded()) {
            return null;
        }

        FragmentManager fragmentManager = fragment.getParentFragmentManager();
        int count = fragmentManager.getBackStackEntryCount();
        int index = getIndexAtBackStack(fragment);
        if (index < 0 || index > count - 2) {
            return null;
        }

        FragmentManager.BackStackEntry backStackEntry = fragmentManager.getBackStackEntryAt(index + 1);
        Fragment found = fragmentManager.findFragmentByTag(backStackEntry.getName());
        if (found instanceof AwesomeFragment successor && successor.isAdded()) {
            return successor;
        }
        return null;
    }

    @Nullable
    public static AwesomeFragment getFragmentBefore(@NonNull AwesomeFragment fragment) {
        if (!fragment.isAdded()) {
            return null;
        }
        FragmentManager fragmentManager = fragment.getParentFragmentManager();
        int count = fragmentManager.getBackStackEntryCount();
        int index = getIndexAtBackStack(fragment);
        if (index < 1 || index > count - 1) {
            return null;
        }

        FragmentManager.BackStackEntry backStackEntry = fragmentManager.getBackStackEntryAt(index - 1);
        Fragment found = fragmentManager.findFragmentByTag(backStackEntry.getName());
        if (found instanceof AwesomeFragment precursor && precursor.isAdded()) {
            return precursor;
        }

        return null;
    }

    public static int getIndexAtBackStack(@NonNull AwesomeFragment fragment) {
        if (!fragment.isAdded()) {
            return -1;
        }
        FragmentManager fragmentManager = fragment.getParentFragmentManager();
        int count = fragmentManager.getBackStackEntryCount();
        for (int i = 0; i < count; i++) {
            FragmentManager.BackStackEntry backStackEntry = fragmentManager.getBackStackEntryAt(i);
            String tag = fragment.getTag();
            if (tag != null && tag.equals(backStackEntry.getName())) {
                return i;
            }
        }
        return -1;
    }

    public static int getBackStackEntryCount(@NonNull AwesomeFragment fragment) {
        FragmentManager fragmentManager = fragment.getChildFragmentManager();
        return fragmentManager.getBackStackEntryCount();
    }

    @Nullable
    public static AwesomeFragment findAwesomeFragment(@NonNull FragmentManager fragmentManager, @NonNull String tag) {
        Fragment fragment = findFragment(fragmentManager, tag);
        if (fragment instanceof AwesomeFragment) {
            return (AwesomeFragment) fragment;
        }
        return null;
    }

    @Nullable
    public static AwesomeFragment findAwesomeFragment(@NonNull FragmentManager fragmentManager, @NonNull Class<? extends Fragment> type) {
        Fragment fragment = findFragment(fragmentManager, type);
        if (fragment instanceof AwesomeFragment) {
            return (AwesomeFragment) fragment;
        }
        return null;
    }

    @Nullable
    public static Fragment findFragment(@NonNull FragmentManager fragmentManager, @NonNull String tag) {
        if (fragmentManager.isDestroyed()) {
            return null;
        }

        List<Fragment> fragments = fragmentManager.getFragments();
        int count = fragments.size();

        for (int i = count - 1; i > -1; i--) {
            Fragment fragment = fragments.get(i);
            if (!fragment.isAdded()) {
                continue;
            }

            if (tag.equals(fragment.getTag())) {
                return fragment;
            }

            Fragment child = findFragment(fragment.getChildFragmentManager(), tag);
            if (child != null) {
                return child;
            }
        }

        return null;
    }

    @Nullable
    public static Fragment findFragment(@NonNull FragmentManager fragmentManager, @NonNull Class<? extends Fragment> type) {
        if (fragmentManager.isDestroyed()) {
            return null;
        }

        List<Fragment> fragments = fragmentManager.getFragments();
        int count = fragments.size();

        for (int i = count - 1; i > -1; i--) {
            Fragment fragment = fragments.get(i);
            if (!fragment.isAdded()) {
                continue;
            }

            if (type.isInstance(fragment)) {
                return fragment;
            }

            Fragment child = findFragment(fragment.getChildFragmentManager(), type);
            if (child != null) {
                return child;
            }
        }

        return null;
    }

    public static void handlePresentFragment(@NonNull FragmentManager fragmentManager, int containerId, @NonNull AwesomeFragment fragment, @NonNull TransitionAnimation animation) {
        handlePresentFragment(fragmentManager, containerId, fragment, animation, null);
    }

    public static void handlePresentFragment(@NonNull FragmentManager fragmentManager, int containerId, @NonNull AwesomeFragment fragment, @NonNull TransitionAnimation animation, @Nullable AwesomeFragment presenting) {
        if (fragmentManager.isDestroyed()) {
            return;
        }

        markContainerId(fragment, containerId);
        FragmentTransaction transaction = fragmentManager.beginTransaction();
        transaction.setReorderingAllowed(true);
        transaction.setTransition(FragmentTransaction.TRANSIT_FRAGMENT_OPEN);
        AwesomeFragment topFragment = null;
        if (presenting != null && presenting.isAdded() && presenting.getParentFragmentManager() == fragmentManager) {
            topFragment = presenting;
        }
        if (topFragment == null) {
            int backStackCount = fragmentManager.getBackStackEntryCount();
            for (int i = backStackCount - 1; i >= 0; i--) {
                FragmentManager.BackStackEntry entry = fragmentManager.getBackStackEntryAt(i);
                Fragment found = fragmentManager.findFragmentByTag(entry.getName());
                if (found instanceof AwesomeFragment awesomeFragment && awesomeFragment.isAdded() && awesomeFragment.getContainerId() == containerId) {
                    topFragment = awesomeFragment;
                    break;
                }
            }
        }
        if (topFragment == null) {
            Fragment primary = fragmentManager.getPrimaryNavigationFragment();
            if (primary instanceof AwesomeFragment primaryAwesome && primaryAwesome.isAdded() && primaryAwesome.getId() == containerId) {
                topFragment = primaryAwesome;
            }
        }
        if (topFragment == null) {
            Fragment found = fragmentManager.findFragmentById(containerId);
            if (found instanceof AwesomeFragment awesomeFragment) {
                topFragment = awesomeFragment;
            }
        }
        if (topFragment != null && topFragment.isAdded()) {
            topFragment.setAnimation(animation);
            transaction.setMaxLifecycle(topFragment, Lifecycle.State.STARTED);
            if (fragment.getPresentationStyle() == PresentationStyle.CurrentContext) {
                transaction.hide(topFragment);
            }
        }
        fragment.setAnimation(animation);

        transaction.add(containerId, fragment, fragment.getSceneId());
        transaction.addToBackStack(fragment.getSceneId());
        transaction.commit();

        fragmentManager.executePendingTransactions();
    }

    public static void handleDismissFragment(@NonNull AwesomeFragment presenting, @NonNull AwesomeFragment presented, @Nullable AwesomeFragment top, @NonNull TransitionAnimation animation) {
        handleDismissFragment(presenting, presented, top, animation, null);
    }

    public static void handleDismissFragment(@NonNull AwesomeFragment presenting, @NonNull AwesomeFragment presented, @Nullable AwesomeFragment top, @NonNull TransitionAnimation animation, @Nullable Runnable completion) {
        if (!presenting.isAdded() || !presented.isAdded()) {
            if (completion != null) {
                completion.run();
            }
            return;
        }

        FragmentManager fragmentManager = presenting.getParentFragmentManager();
        if (fragmentManager.isDestroyed()
                || presented.getParentFragmentManager() != fragmentManager
                || getIndexAtBackStack(presented) < 0) {
            if (completion != null) {
                completion.run();
            }
            return;
        }

        AwesomeFragment topMost = top;
        if (topMost == null) {
            Fragment found = fragmentManager.findFragmentById(presenting.getContainerId());
            if (found instanceof AwesomeFragment awesomeFragment) {
                topMost = awesomeFragment;
            }
        }
        if (topMost == null) {
            topMost = presented;
        }
        topMost.setAnimation(animation);
        presenting.setAnimation(animation);

        AwesomeFragment prePopPresentedResolved = resolveResultFragment(presented);

        AwesomeFragment topToDemote = topMost.isAdded() ? topMost : presented;
        if (topToDemote.isAdded() && topToDemote.getParentFragmentManager() == fragmentManager) {
            fragmentManager.beginTransaction().setMaxLifecycle(topToDemote, Lifecycle.State.STARTED).commitNow();
        }
        if (presented != topToDemote && presented.isAdded() && presented.getParentFragmentManager() == fragmentManager) {
            fragmentManager.beginTransaction().setMaxLifecycle(presented, Lifecycle.State.STARTED).commitNow();
        }
        boolean popped = fragmentManager.popBackStackImmediate(presented.getSceneId(), FragmentManager.POP_BACK_STACK_INCLUSIVE);
        if (!popped) {
            if (completion != null) {
                completion.run();
            }
            return;
        }
        if (presenting.isAdded()) {
            presenting.setNeedsBackPressedCallbackUpdate();
        }

        Bundle args = getArguments(presented);
        String presentingSceneId = args.getString(PresentableActivity.ARG_PRESENTING_SCENE_ID);
        AwesomeFragment presentedResolved = presented.hasLocalResult() ? presented : prePopPresentedResolved;
        boolean consumed = presentingSceneId != null
                && dispatchFragmentResult(presenting, presented.getRequestCode(), presentedResolved, presentingSceneId);
        if (!consumed) {
            handleFragmentResult(presenting, presented.getRequestCode(), presentedResolved);
        }
        if (completion != null) {
            completion.run();
        }
    }

    @NonNull
    public static AwesomeFragment resolveResultFragment(@NonNull AwesomeFragment carrier) {
        if (carrier.hasLocalResult()) {
            return carrier;
        }
        AwesomeFragment active = null;
        if (carrier instanceof TabBarFragment tabBarFragment) {
            active = tabBarFragment.getSelectedFragment();
        } else if (carrier instanceof StackFragment stackFragment) {
            active = stackFragment.getTopFragment();
        } else if (carrier instanceof DrawerFragment drawerFragment) {
            active = drawerFragment.isMenuPrimary() ? drawerFragment.getMenuFragment() : drawerFragment.getContentFragment();
        } else if (carrier.isAdded()) {
            Fragment primary = carrier.getChildFragmentManager().getPrimaryNavigationFragment();
            if (primary instanceof AwesomeFragment awesomePrimary) {
                active = awesomePrimary;
            }
        }
        if (active != null && active != carrier) {
            AwesomeFragment resolved = resolveResultFragment(active);
            if (resolved.hasLocalResult()) {
                return resolved;
            }
        }
        return carrier;
    }

    private static boolean dispatchFragmentResult(AwesomeFragment presenting, int requestCode, AwesomeFragment resultFragment, String sceneId) {
        if (sceneId.equals(presenting.getSceneId())) {
            handleFragmentResult(presenting, requestCode, resultFragment);
            return true;
        }

        List<AwesomeFragment> fragments = presenting.getChildAwesomeFragments();
        for (int i = 0; i < fragments.size(); i++) {
            AwesomeFragment fragment = fragments.get(i);
            boolean consumed = dispatchFragmentResult(fragment, requestCode, resultFragment, sceneId);
            if (consumed) {
                return true;
            }
        }

        return false;
    }

    public static void handleFragmentResult(AwesomeFragment target, AwesomeFragment resultFragment) {
        handleFragmentResult(target, resultFragment.getRequestCode(), resolveResultFragment(resultFragment));
    }

    public static void handleFragmentResult(AwesomeFragment target, int requestCode, AwesomeFragment resultFragment) {
        final int resultCode = resultFragment.getResultCode();
        final Bundle data = resultFragment.getResultData();

        if (target.isAdded()) {
            target.onFragmentResult(requestCode, resultCode, data);
        }
    }

    public static boolean isRemoving(@NonNull AwesomeFragment fragment) {
        if (fragment.isRemoving()) {
            return true;
        }

        AwesomeFragment parent = fragment.getParentAwesomeFragment();
        if (parent != null) {
            return isRemoving(parent);
        }

        return false;
    }

    public static boolean isHidden(@NonNull AwesomeFragment fragment) {
        if (fragment.isHidden()) {
            return true;
        }

        AwesomeFragment parent = fragment.getParentAwesomeFragment();
        if (parent != null) {
            return isHidden(parent);
        }

        return false;
    }

    @NonNull
    public static AwesomeFragment getModalHost(@NonNull AwesomeFragment fragment) {
        AwesomeFragment host = fragment;
        while (host.getParentAwesomeFragment() != null) {
            host = host.getParentAwesomeFragment();
        }
        return host;
    }

    public static boolean isCoveredByPresentation(@NonNull AwesomeFragment fragment) {
        return getModalHost(fragment).getPresentedFragment() != null;
    }

    public static boolean isCoveredInContainers(@NonNull AwesomeFragment fragment) {
        AwesomeFragment child = fragment;
        AwesomeFragment parent = child.getParentAwesomeFragment();
        while (parent != null) {
            if (parent instanceof StackFragment stack) {
                AwesomeFragment top = stack.getTopFragment();
                if (top != null && top != child) {
                    return true;
                }
            } else if (parent instanceof TabBarFragment tabs) {
                AwesomeFragment selected = tabs.getSelectedFragment();
                if (selected != null && selected != child) {
                    return true;
                }
            } else if (parent instanceof DrawerFragment drawer) {
                if (drawer.isMenuPrimary()) {
                    if (child == drawer.getContentFragment()) {
                        return true;
                    }
                } else {
                    if (child == drawer.getMenuFragment()) {
                        return true;
                    }
                }
            }
            child = parent;
            parent = child.getParentAwesomeFragment();
        }
        return false;
    }

    @NonNull
    public static List<String> collectLeafSceneIds(@Nullable AwesomeFragment fragment) {
        List<String> out = new ArrayList<>();
        collectLeafSceneIds(fragment, out);
        return out;
    }

    public static void collectLeafSceneIds(@Nullable AwesomeFragment fragment, @NonNull List<String> out) {
        if (fragment == null || !fragment.isAdded()) {
            return;
        }
        if (fragment.isLeafAwesomeFragment()) {
            out.add(fragment.getSceneId());
            return;
        }
        if (fragment instanceof DrawerFragment drawer) {
            collectLeafSceneIds(drawer.getMenuFragment(), out);
            collectLeafSceneIds(drawer.getContentFragment(), out);
            return;
        }
        List<AwesomeFragment> children = fragment.getChildAwesomeFragments();
        for (int i = children.size() - 1; i >= 0; i--) {
            collectLeafSceneIds(children.get(i), out);
        }
    }
}
