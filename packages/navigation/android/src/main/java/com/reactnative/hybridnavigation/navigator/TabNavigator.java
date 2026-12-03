package com.reactnative.hybridnavigation.navigator;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.facebook.react.bridge.ReadableArray;
import com.facebook.react.bridge.ReadableMap;
import com.navigation.androidx.AwesomeFragment;
import com.navigation.androidx.StackFragment;
import com.navigation.androidx.TabBarFragment;
import com.navigation.androidx.TransitionAnimation;
import com.reactnative.hybridnavigation.DispatchResult;
import com.reactnative.hybridnavigation.HybridFragment;
import com.reactnative.hybridnavigation.Navigator;
import com.reactnative.hybridnavigation.ReactManager;
import com.reactnative.hybridnavigation.ReactTabBarFragment;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class TabNavigator implements Navigator {

    private final List<String> supportActions = Collections.singletonList("switchTab");

    @Override
    @NonNull
    public String name() {
        return "tabs";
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

        ReadableMap tabs = layout.getMap(name());
        if (tabs == null) {
            throw new IllegalArgumentException("tabs should be an object");
        }

        ReadableArray children = tabs.getArray("children");
        if (children == null) {
            throw new IllegalArgumentException("children is required and it is an array");
        }

        List<AwesomeFragment> fragments = createChildrenFragment(children);

        if (fragments.isEmpty()) {
            throw new IllegalArgumentException("tabs layout should has a child at least");
        }

        ReactTabBarFragment tabBarFragment = new ReactTabBarFragment();
        tabBarFragment.setChildFragments(fragments);
        if (tabs.hasKey("options")) {
            setTabsOptions(tabs, tabBarFragment);
        }

        return tabBarFragment;
    }

    private void setTabsOptions(ReadableMap tabs, ReactTabBarFragment tabBarFragment) {
        ReadableMap options = tabs.getMap("options");
        if (options == null) {
            throw new IllegalArgumentException("options should be an object");
        }

        Bundle bundle = new Bundle();
        if (options.hasKey("selectedIndex")) {
            int selectedIndex = options.getInt("selectedIndex");
            tabBarFragment.setSelectedIndex(selectedIndex);
            bundle.putInt("selectedIndex", selectedIndex);
        }

        tabBarFragment.setOptions(bundle);
    }

    @NonNull
    private List<AwesomeFragment> createChildrenFragment(ReadableArray children) {
        List<AwesomeFragment> fragments = new ArrayList<>();
        for (int i = 0, size = children.size(); i < size; i++) {
            ReadableMap child = children.getMap(i);
            AwesomeFragment awesomeFragment = getReactManager().createFragment(child);
            if (awesomeFragment != null) {
                fragments.add(awesomeFragment);
            }
        }
        return fragments;
    }

    @Nullable
    @Override
    public Bundle buildRouteGraph(@NonNull AwesomeFragment fragment) {
        if (!(fragment instanceof TabBarFragment tabBarFragment) || !fragment.isAdded()) {
            return null;
        }

		ArrayList<Bundle> children = buildChildrenGraph(tabBarFragment);
        Bundle graph = new Bundle();
        graph.putString("layout", name());
        graph.putString("sceneId", fragment.getSceneId());
        graph.putParcelableArrayList("children", children);
        graph.putString("mode", Navigator.Util.getMode(fragment));
        graph.putStringArrayList("tabKeys", ReactTabBarFragment.tabKeys(tabBarFragment));
        graph.putInt("selectedIndex", tabBarFragment.getSelectedIndex());
        return graph;
    }

    @NonNull
    private ArrayList<Bundle> buildChildrenGraph(TabBarFragment tabs) {
        ArrayList<Bundle> children = new ArrayList<>();
        List<AwesomeFragment> fragments = tabs.getChildAwesomeFragments();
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
        if (!(fragment instanceof TabBarFragment tabBarFragment) || !fragment.isAdded()) {
            return null;
        }

		return getReactManager().primaryFragment(tabBarFragment.getSelectedFragment());
    }

    @Override
    public void handleNavigation(@NonNull AwesomeFragment target, @NonNull String action, @NonNull ReadableMap extras, @NonNull Callback callback) {
        TabBarFragment tabBarFragment = target.getTabBarFragment();
        if (tabBarFragment == null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Target scene is not inside a tab bar."));
            return;
        }

        if ("switchTab".equals(action)) {
            handleSwitchTab(tabBarFragment, extras, callback);
            return;
        }
        callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Unsupported tab action: " + action));
    }

    private void handleSwitchTab(@NonNull TabBarFragment tabBarFragment, @NonNull ReadableMap extras, @NonNull Callback callback) {
        int to;
        if (extras.hasKey("tabKey") && !extras.isNull("tabKey")) {
            String tabKey = extras.getString("tabKey");
            to = ReactTabBarFragment.tabKeys(tabBarFragment).indexOf(tabKey);
            if (to < 0) {
                callback.invoke(DispatchResult.fail(DispatchResult.CODE_SCENE_NOT_FOUND, "Can't find tab for key: " + tabKey));
                return;
            }
        } else {
            if (!extras.hasKey("to") || extras.isNull("to")) {
                callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Tab index or tabKey is required for switchTab."));
                return;
            }
            to = extras.getInt("to");
        }
        int tabCount = tabBarFragment.getChildAwesomeFragments().size();
        if (to < 0 || to >= tabCount) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Tab index out of bounds: " + to));
            return;
        }
        if (tabBarFragment.getSelectedIndex() == to) {
            callback.invoke(DispatchResult.ok());
            return;
        }

        popToStackRootIfNeeded(extras, tabBarFragment);

        tabBarFragment.setSelectedIndex(to, () -> callback.invoke(DispatchResult.ok()));
    }

    private void popToStackRootIfNeeded(@NonNull ReadableMap extras, TabBarFragment tabBarFragment) {
        boolean popToRoot = extras.hasKey("popToRoot") && extras.getBoolean("popToRoot");
        if (!popToRoot) {
            return;
        }

        StackFragment stackFragment = tabBarFragment.requireSelectedFragment().getStackFragment();
        if (stackFragment != null && stackFragment.getChildAwesomeFragments().size() > 1) {
            stackFragment.popToRootFragment(() -> {
            }, TransitionAnimation.None);
        }
    }

    private ReactManager getReactManager() {
        return ReactManager.get();
    }

}
