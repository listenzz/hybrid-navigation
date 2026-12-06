package com.reactnative.hybridnavigation.navigator;

import android.os.Bundle;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.facebook.react.bridge.Arguments;
import com.facebook.react.bridge.ReadableArray;
import com.facebook.react.bridge.ReadableMap;
import com.navigation.androidx.AwesomeFragment;
import com.navigation.androidx.DrawerFragment;
import com.navigation.androidx.FragmentHelper;
import com.navigation.androidx.StackFragment;
import com.navigation.androidx.TabBarFragment;
import com.navigation.androidx.TransitionAnimation;
import com.reactnative.hybridnavigation.DispatchResult;
import com.reactnative.hybridnavigation.HybridFragment;
import com.reactnative.hybridnavigation.Navigator;
import com.reactnative.hybridnavigation.ReactManager;
import com.reactnative.hybridnavigation.ReactStackFragment;
import com.reactnative.hybridnavigation.RemovalPlan;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class StackNavigator implements Navigator {

    private final List<String> supportActions = Arrays.asList("push", "pop", "popTo", "popToRoot", "redirectTo");

    @Override
    @NonNull
    public String name() {
        return "stack";
    }

    @Override
    @NonNull
    public List<String> supportActions() {
        return supportActions;
    }

    @Override
    public boolean handles(@NonNull AwesomeFragment fragment) {
        return getClass() == StackNavigator.class && fragment instanceof StackFragment;
    }

    @Override
    @Nullable
    public AwesomeFragment createFragment(@NonNull ReadableMap layout) {
        if (!layout.hasKey(name())) {
            return null;
        }

        ReadableMap stack = layout.getMap(name());
        if (stack == null) {
            throw new IllegalArgumentException("stack should be an object.");
        }

        ReadableArray children = stack.getArray("children");
        if (children == null || children.size() == 0) {
            throw new IllegalArgumentException("children is required, and it is a non-empty array.");
        }

        ReadableMap root = children.getMap(0);
        AwesomeFragment rootFragment = getReactManager().createFragment(root);
        if (rootFragment == null) {
            throw new IllegalArgumentException("can't create stack component with " + layout);
        }

        ReactStackFragment stackFragment = new ReactStackFragment();
        stackFragment.setRootFragment(rootFragment);
        return stackFragment;
    }

    @Nullable
    @Override
    public Bundle buildRouteGraph(@NonNull AwesomeFragment fragment) {
        if (!(fragment instanceof StackFragment stackFragment) || !fragment.isAdded()) {
            return null;
        }

		ArrayList<Bundle> children = buildChildrenGraph(stackFragment);
        Bundle graph = new Bundle();
        graph.putString("layout", name());
        graph.putString("sceneId", stackFragment.getSceneId());
        graph.putParcelableArrayList("children", children);
        graph.putString("mode", Navigator.Util.getMode(fragment));
        return graph;
    }

    @NonNull
    private ArrayList<Bundle> buildChildrenGraph(StackFragment stack) {
        ArrayList<Bundle> children = new ArrayList<>();
        List<AwesomeFragment> fragments = stack.getChildAwesomeFragments();
        for (int i = 0; i < fragments.size(); i++) {
            AwesomeFragment child = fragments.get(i);
            Bundle graph = getReactManager().buildRouteGraph(child);
            if (graph != null) {
                children.add(graph);
            }
        }
        return children;
    }

    @Override
    public HybridFragment primaryFragment(@NonNull AwesomeFragment fragment) {
        if (!(fragment instanceof StackFragment stackFragment) || !fragment.isAdded()) {
            return null;
        }
		return getReactManager().primaryFragment(stackFragment.getTopFragment());
    }

    @Override
    public void handleNavigation(@NonNull AwesomeFragment target, @NonNull String action, @NonNull ReadableMap extras, @NonNull Callback callback) {
        StackFragment stackFragment = getStackFragment(target);
        if (stackFragment == null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Target scene is not inside a navigation stack."));
            return;
        }

        switch (action) {
            case "push":
                handlePush(stackFragment, target, extras, callback);
                break;
            case "pop":
                handlePop(stackFragment, target, callback);
                break;
            case "popTo":
                handlePopTo(stackFragment, extras, callback);
                break;
            case "popToRoot":
                stackFragment.popToRootFragment(() -> callback.invoke(DispatchResult.ok()));
                break;
            case "redirectTo":
                handleRedirectTo(stackFragment, extras, target, callback);
                break;
            default:
                callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Unsupported stack action: " + action));
                break;
        }
    }

    private boolean isCallerCoveredInStack(@NonNull AwesomeFragment caller) {
        return FragmentHelper.isCoveredByPresentation(caller) || FragmentHelper.isCoveredInContainers(caller);
    }

    @NonNull
    @Override
    public RemovalPlan planRemoval(@NonNull AwesomeFragment target, @NonNull String action, @NonNull ReadableMap extras) {
        StackFragment stackFragment = getStackFragment(target);
        if (stackFragment == null) {
            return RemovalPlan.fail(DispatchResult.CODE_INVALID_ACTION);
        }
        FragmentManager fragmentManager = stackFragment.getChildFragmentManager();
        int count = fragmentManager.getBackStackEntryCount();
        switch (action) {
            case "pop": {
                if (isCallerCoveredInStack(target)) {
                    return RemovalPlan.fail(DispatchResult.CODE_COVERED);
                }
                if (count <= 1) {
                    return RemovalPlan.fail(DispatchResult.CODE_INVALID_ACTION);
                }
                return RemovalPlan.ok(FragmentHelper.collectLeafSceneIds(stackFragment.getTopFragment()), "pop", null);
            }
            case "popTo": {
                String moduleName = extras.getString("moduleName");
                if (moduleName == null) {
                    return RemovalPlan.fail(DispatchResult.CODE_INVALID_ACTION);
                }
                AwesomeFragment dest = findFragmentForPopTo(moduleName, inclusive(extras), fragmentManager);
                if (dest == null) {
                    return RemovalPlan.fail(DispatchResult.CODE_SCENE_NOT_FOUND);
                }
                int destIndex = FragmentHelper.getIndexAtBackStack(dest);
                if (destIndex < 0 || destIndex + 1 >= count) {
                    return RemovalPlan.noop();
                }
                List<String> sceneIds = collectBackStackLeafSceneIdsAbove(fragmentManager, destIndex);
                return RemovalPlan.ok(sceneIds, "popTo", null);
            }
            case "popToRoot": {
                if (count <= 1) {
                    return RemovalPlan.noop();
                }
                List<String> sceneIds = collectBackStackLeafSceneIdsAbove(fragmentManager, 0);
                return RemovalPlan.ok(sceneIds, "popToRoot", null);
            }
            case "redirectTo": {
                int targetIndex = target.getParentFragment() == stackFragment ? FragmentHelper.getIndexAtBackStack(target) : -1;
                if (targetIndex < 0) {
                    return RemovalPlan.noop();
                }
                List<String> sceneIds = collectBackStackLeafSceneIdsAbove(fragmentManager, targetIndex - 1);
                return RemovalPlan.ok(sceneIds, "redirectTo", null);
            }
            default:
                return RemovalPlan.noop();
        }
    }

    @NonNull
    private List<String> collectBackStackLeafSceneIdsAbove(@NonNull FragmentManager fragmentManager, int exclusiveIndex) {
        List<String> sceneIds = new ArrayList<>();
        int count = fragmentManager.getBackStackEntryCount();
        for (int i = count - 1; i > exclusiveIndex; i--) {
            FragmentManager.BackStackEntry entry = fragmentManager.getBackStackEntryAt(i);
            Fragment found = fragmentManager.findFragmentByTag(entry.getName());
            if (found instanceof AwesomeFragment awesomeFragment) {
                FragmentHelper.collectLeafSceneIds(awesomeFragment, sceneIds);
            }
        }
        return sceneIds;
    }

    private void handlePop(@NonNull StackFragment stackFragment, @NonNull AwesomeFragment caller, @NonNull Callback callback) {
        if (isCallerCoveredInStack(caller)) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_COVERED, "Target scene is covered."));
            return;
        }
        if (stackFragment.getChildFragmentManager().getBackStackEntryCount() <= 1) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Cannot pop the root scene of a stack."));
            return;
        }
        stackFragment.popFragment(() -> callback.invoke(DispatchResult.ok()));
    }

    private void handleRedirectTo(@NonNull StackFragment stackFragment, @NonNull ReadableMap extras, @NonNull AwesomeFragment target, @NonNull Callback callback) {
        AwesomeFragment fragment = createFragmentWithExtras(extras);
        if (fragment == null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Unable to create target screen for redirectTo."));
            return;
        }
        stackFragment.redirectToFragment(fragment, () -> callback.invoke(DispatchResult.ok(fragment.getSceneId())), TransitionAnimation.Redirect, target);
    }

    private void handlePopTo(@NonNull StackFragment stackFragment, @NonNull ReadableMap extras, @NonNull Callback callback) {
        String moduleName = extras.getString("moduleName");
        if (moduleName == null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "moduleName is required for popTo."));
            return;
        }

        FragmentManager fragmentManager = stackFragment.getChildFragmentManager();
        AwesomeFragment fragment = findFragmentForPopTo(moduleName, inclusive(extras), fragmentManager);
        if (fragment == null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_SCENE_NOT_FOUND, "Can't find target scene to popTo: " + moduleName));
            return;
        }

        stackFragment.popToFragment(fragment, () -> callback.invoke(DispatchResult.ok()));
    }

    private boolean inclusive(@NonNull ReadableMap extras) {
        if (extras.hasKey("inclusive") && !extras.isNull("inclusive")) {
            return extras.getBoolean("inclusive");
        }
        return false;
    }

    @Nullable
    private AwesomeFragment findFragmentForPopTo(String moduleName, boolean inclusive, FragmentManager fragmentManager) {
        int count = fragmentManager.getBackStackEntryCount();
        for (int i = count - 1; i > -1; i--) {
            FragmentManager.BackStackEntry entry = fragmentManager.getBackStackEntryAt(i);
            if (TextUtils.isEmpty(entry.getName())) {
                continue;
            }

            Fragment fragment = fragmentManager.findFragmentByTag(entry.getName());
            if (!(fragment instanceof AwesomeFragment awesomeFragment)) {
                continue;
            }

            boolean match = moduleName.equals(awesomeFragment.getSceneId())
                    || (awesomeFragment instanceof HybridFragment hybridFragment && moduleName.equals(hybridFragment.getModuleName()));
            if (!match) {
                continue;
            }

            if (inclusive && i > 0) {
                FragmentManager.BackStackEntry e = fragmentManager.getBackStackEntryAt(i - 1);
                return (AwesomeFragment) fragmentManager.findFragmentByTag(e.getName());
            }
            return awesomeFragment;
        }

        return null;
    }

    private void handlePush(@NonNull StackFragment stackFragment, @NonNull AwesomeFragment caller, @NonNull ReadableMap extras, @NonNull Callback callback) {
        if (isCallerCoveredInStack(caller)) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_COVERED, "Target scene is covered in its stack."));
            return;
        }

        AwesomeFragment fragment = createFragmentWithExtras(extras);
        if (fragment == null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Unable to create target screen for push."));
            return;
        }
        int requestCode = getRequestCode(extras);
        if (requestCode != 0) {
            fragment.setRequestCode(requestCode);
            if (caller != stackFragment && caller != stackFragment.getTopFragment()) {
                fragment.setPushCallerSceneId(caller.getSceneId());
            }
        }
        stackFragment.pushFragment(fragment, () -> callback.invoke(DispatchResult.ok(fragment.getSceneId())));
    }

    private int getRequestCode(@NonNull ReadableMap extras) {
        if (extras.hasKey("requestCode") && !extras.isNull("requestCode")) {
            return extras.getInt("requestCode");
        }
        return 0;
    }

    private AwesomeFragment createFragmentWithExtras(@NonNull ReadableMap extras) {
        if (!extras.hasKey("moduleName") || extras.isNull("moduleName")) {
            return null;
        }

        String moduleName = extras.getString("moduleName");
        if (moduleName == null) {
            return null;
        }

        Bundle props = buildProps(extras);
        Bundle options = buildOptions(extras);
        return getReactManager().createFragment(moduleName, props, options);
    }

    @Nullable
    private Bundle buildOptions(@NonNull ReadableMap extras) {
        if (extras.hasKey("options") && !extras.isNull("options")) {
            ReadableMap options = extras.getMap("options");
            if (options != null) {
                return Arguments.toBundle(options);
            }
        }
        return null;
    }

    @Nullable
    private Bundle buildProps(@NonNull ReadableMap extras) {
        if (extras.hasKey("props") && !extras.isNull("props")) {
            ReadableMap props = extras.getMap("props");
            if (props != null) {
                return Arguments.toBundle(props);
            }
        }
        return null;
    }

    private StackFragment getStackFragment(AwesomeFragment fragment) {
        if (fragment == null) {
            return null;
        }

        StackFragment stackFragment = fragment.getStackFragment();
        if (stackFragment != null) {
            return stackFragment;
        }

        return stackFragmentFromDrawerIfExist(fragment);
    }

    @Nullable
    private StackFragment stackFragmentFromDrawerIfExist(AwesomeFragment fragment) {
        DrawerFragment drawerFragment = fragment.getDrawerFragment();
        if (drawerFragment == null) {
            return null;
        }

        AwesomeFragment content = drawerFragment.getContentFragment();
        if (content == null) {
            return null;
        }

        TabBarFragment tabBarFragment = content.getTabBarFragment();
        if (tabBarFragment != null) {
            AwesomeFragment selected = tabBarFragment.getSelectedFragment();
            return selected != null ? selected.getStackFragment() : null;
        }

        return content.getStackFragment();
    }

    private ReactManager getReactManager() {
        return ReactManager.get();
    }
}
