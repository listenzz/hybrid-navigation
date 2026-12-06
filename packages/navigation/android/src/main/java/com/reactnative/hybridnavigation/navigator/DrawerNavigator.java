package com.reactnative.hybridnavigation.navigator;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.facebook.react.bridge.ReadableArray;
import com.facebook.react.bridge.ReadableMap;
import com.navigation.androidx.AwesomeFragment;
import com.navigation.androidx.DrawerFragment;
import com.reactnative.hybridnavigation.DispatchResult;
import com.reactnative.hybridnavigation.HybridFragment;
import com.reactnative.hybridnavigation.Navigator;
import com.reactnative.hybridnavigation.ReactDrawerFragment;
import com.reactnative.hybridnavigation.ReactManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class DrawerNavigator implements Navigator {

    private final List<String> supportActions = Arrays.asList("toggleMenu", "openMenu", "closeMenu", "setMenuInteractive");

    @Override
    @NonNull
    public String name() {
        return "drawer";
    }

    @Override
    public boolean handles(@NonNull AwesomeFragment fragment) {
        return getClass() == DrawerNavigator.class && fragment instanceof DrawerFragment;
    }

    @Override
    @Nullable
    public AwesomeFragment createFragment(@NonNull ReadableMap layout) {
        if (!layout.hasKey(name())) {
            return null;
        }

        ReadableMap drawer = layout.getMap(name());
        if (drawer == null) {
            throw new IllegalArgumentException("drawer should be an object.");
        }

        ReadableArray children = drawer.getArray("children");
        boolean match = children != null && children.size() == 2;
        if (!match) {
            throw new IllegalArgumentException("the drawer layout should had and only had two children");
        }

        ReadableMap content = children.getMap(0);
        ReadableMap menu = children.getMap(1);

        AwesomeFragment contentFragment = getReactManager().createFragment(content);
        if (contentFragment == null) {
            throw new IllegalArgumentException("can't create drawer content component with " + content);
        }
        AwesomeFragment menuFragment = getReactManager().createFragment(menu);
        if (menuFragment == null) {
            throw new IllegalArgumentException("can't create drawer menu component with " + menu);
        }

        ReactDrawerFragment drawerFragment = new ReactDrawerFragment();
        drawerFragment.setMenuFragment(menuFragment);
        drawerFragment.setContentFragment(contentFragment);

        if (drawer.hasKey("options") && !drawer.isNull("options")) {
            setDrawerOptions(drawer, drawerFragment);
        }

        return drawerFragment;
    }

    private void setDrawerOptions(ReadableMap drawer, ReactDrawerFragment drawerFragment) {
        ReadableMap options = drawer.getMap("options");
        if (options == null) {
            throw new IllegalArgumentException("options should be an object");
        }

        if (options.hasKey("maxDrawerWidth") && !options.isNull("maxDrawerWidth")) {
            int maxDrawerWidth = options.getInt("maxDrawerWidth");
            drawerFragment.setMaxDrawerWidth(maxDrawerWidth);
        }

        if (options.hasKey("minDrawerMargin") && !options.isNull("minDrawerMargin")) {
            int minDrawerMargin = options.getInt("minDrawerMargin");
            drawerFragment.setMinDrawerMargin(minDrawerMargin);
        }

        if (options.hasKey("menuInteractive") && !options.isNull("menuInteractive")) {
            boolean interactive = options.getBoolean("menuInteractive");
            drawerFragment.setMenuInteractive(interactive);
        }
    }

    @Nullable
    @Override
    public Bundle buildRouteGraph(@NonNull AwesomeFragment fragment) {
        if (!(fragment instanceof DrawerFragment drawerFragment) || !fragment.isAdded()) {
            return null;
        }

		ArrayList<Bundle> children = buildChildrenGraph(drawerFragment);
        Bundle graph = new Bundle();
        graph.putString("layout", name());
        graph.putString("sceneId", fragment.getSceneId());
        graph.putParcelableArrayList("children", children);
        graph.putString("mode", Navigator.Util.getMode(fragment));
        graph.putBoolean("menuOpened", drawerFragment.isMenuOpened());
        return graph;
    }

    @NonNull
    private ArrayList<Bundle> buildChildrenGraph(DrawerFragment drawer) {
        ArrayList<Bundle> children = new ArrayList<>();
        List<AwesomeFragment> fragments = drawer.getChildAwesomeFragments();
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
        if (!(fragment instanceof DrawerFragment drawerFragment) || !fragment.isAdded()) {
            return null;
        }

		if (drawerFragment.isMenuPrimary()) {
            return getReactManager().primaryFragment(drawerFragment.getMenuFragment());
        }
        return getReactManager().primaryFragment(drawerFragment.getContentFragment());
    }

    @Override
    @NonNull
    public List<String> supportActions() {
        return supportActions;
    }

    @Override
    public void handleNavigation(@NonNull AwesomeFragment target, @NonNull String action, @NonNull ReadableMap extras, @NonNull Callback callback) {
        DrawerFragment drawerFragment = target.getDrawerFragment();
        if (drawerFragment == null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Target scene is not inside a drawer."));
            return;
        }

        switch (action) {
            case "toggleMenu":
                drawerFragment.toggleMenu(() -> callback.invoke(DispatchResult.ok()));
                break;
            case "openMenu":
                drawerFragment.openMenu(() -> callback.invoke(DispatchResult.ok()));
                break;
            case "closeMenu":
                drawerFragment.closeMenu(() -> callback.invoke(DispatchResult.ok()));
                break;
            case "setMenuInteractive":
                boolean enabled = extras.hasKey("enabled") && !extras.isNull("enabled") && extras.getBoolean("enabled");
                drawerFragment.setMenuInteractive(enabled);
                callback.invoke(DispatchResult.ok());
                break;
            default:
                callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Unsupported drawer action: " + action));
                break;
        }
    }

    private ReactManager getReactManager() {
        return ReactManager.get();
    }
}
