package com.reactnative.hybridnavigation.navigator;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.facebook.react.bridge.Arguments;
import com.facebook.react.bridge.ReadableArray;
import com.facebook.react.bridge.ReadableMap;
import com.navigation.androidx.AwesomeFragment;
import com.navigation.androidx.DrawerFragment;
import com.navigation.androidx.StackFragment;
import com.navigation.androidx.TabBarFragment;
import com.navigation.androidx.TransitionAnimation;
import com.reactnative.hybridnavigation.DispatchResult;
import com.reactnative.hybridnavigation.HybridFragment;
import com.reactnative.hybridnavigation.Navigator;
import com.reactnative.hybridnavigation.R;
import com.reactnative.hybridnavigation.ReactFragment;
import com.reactnative.hybridnavigation.ReactManager;
import com.reactnative.hybridnavigation.ReactStackFragment;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class StackNavigator implements Navigator {

    private static final long PUSH_PREWARM_TIMEOUT_MS = 280L;

    private final List<String> supportActions = Arrays.asList("push", "pushLayout", "pop", "popTo", "popToRoot", "redirectTo");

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
        if (children == null) {
            throw new IllegalArgumentException("children is required, and it is an array.");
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
                handlePush(stackFragment, extras, callback);
                break;
            case "pop":
                stackFragment.popFragment(() -> callback.invoke(DispatchResult.ok()));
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
            case "pushLayout":
                handlePushLayout(stackFragment, extras, callback);
                break;
            default:
                callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Unsupported stack action: " + action));
                break;
        }
    }

    private void handlePushLayout(@NonNull StackFragment stackFragment, @NonNull ReadableMap extras, @NonNull Callback callback) {
        ReadableMap layout = extras.getMap("layout");
        AwesomeFragment fragment = getReactManager().createFragment(layout);
        if (fragment == null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Unable to create layout for pushLayout."));
            return;
        }
        int requestCode = getRequestCode(extras);
        if (requestCode != 0) {
            fragment.setRequestCode(requestCode);
        }
        stackFragment.pushFragment(fragment, () -> {
            HybridFragment primary = getReactManager().primaryFragment(fragment);
            callback.invoke(DispatchResult.ok(primary != null ? primary.getSceneId() : fragment.getSceneId()));
        });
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
        if (extras.hasKey("inclusive")) {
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

    private void handlePush(@NonNull StackFragment stackFragment, @NonNull ReadableMap extras, @NonNull Callback callback) {
        AwesomeFragment fragment = createFragmentWithExtras(extras);
        if (fragment == null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Unable to create target screen for push."));
            return;
        }
        int requestCode = getRequestCode(extras);
        if (requestCode != 0) {
            fragment.setRequestCode(requestCode);
        }
        if (fragment instanceof ReactFragment reactFragment) {
            View stackView = stackFragment.getView();
            View container = stackView != null ? stackView.findViewById(R.id.navigation_content) : null;
            if (container != null) {
                int generation = getReactManager().getCommandGeneration();
                boolean prewarming = reactFragment.prepareForAnimatedPush(stackFragment, container, PUSH_PREWARM_TIMEOUT_MS, () -> {
                    if (generation != getReactManager().getCommandGeneration()) {
                        reactFragment.cancelPushPrewarm(true);
                        return;
                    }
                    if (!stackFragment.isAdded() || stackFragment.getActivity() == null
                        || stackFragment.getActivity().isFinishing() || stackFragment.getActivity().isDestroyed()
                        || fragment.isAdded()) {
                        reactFragment.cancelPushPrewarm(true);
                        callback.invoke(DispatchResult.fail(DispatchResult.CODE_HOST_UNAVAILABLE, "Navigation stack is unavailable after push prewarm."));
                        return;
                    }
                    stackFragment.pushFragment(fragment, () -> callback.invoke(DispatchResult.ok(fragment.getSceneId())));
                });
                if (prewarming) {
                    return;
                }
            }
        }
        stackFragment.pushFragment(fragment, () -> callback.invoke(DispatchResult.ok(fragment.getSceneId())));
    }

    private int getRequestCode(@NonNull ReadableMap extras) {
        if (extras.hasKey("requestCode")) {
            return extras.getInt("requestCode");
        }
        return 0;
    }

    private AwesomeFragment createFragmentWithExtras(@NonNull ReadableMap extras) {
        if (!extras.hasKey("moduleName")) {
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
        if (extras.hasKey("options")) {
            return Arguments.toBundle(extras.getMap("options"));
        }
        return null;
    }

    @Nullable
    private Bundle buildProps(@NonNull ReadableMap extras) {
        if (extras.hasKey("props")) {
            return Arguments.toBundle(extras.getMap("props"));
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

        TabBarFragment tabBarFragment = drawerFragment.requireContentFragment().getTabBarFragment();
        if (tabBarFragment != null) {
            return tabBarFragment.requireSelectedFragment().getStackFragment();
        }

        return drawerFragment.requireContentFragment().getStackFragment();
    }

    private ReactManager getReactManager() {
        return ReactManager.get();
    }
}
