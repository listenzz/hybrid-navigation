package com.reactnative.hybridnavigation;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.navigation.androidx.AwesomeFragment;
import com.navigation.androidx.FragmentHelper;
import com.reactnative.hybridnavigation.navigator.DrawerNavigator;
import com.reactnative.hybridnavigation.navigator.ScreenNavigator;
import com.reactnative.hybridnavigation.navigator.StackNavigator;
import com.reactnative.hybridnavigation.navigator.TabNavigator;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

public class NavigatorRegistry {

    private final List<String> layouts = new ArrayList<>();
    private final List<Navigator> navigators = new ArrayList<>();
    private final HashMap<String, Navigator> actionNavigatorPairs = new HashMap<>();
    private final HashMap<String, Navigator> layoutNavigatorPairs = new HashMap<>();

    public NavigatorRegistry() {
        register(new ScreenNavigator());
        register(new StackNavigator());
        register(new TabNavigator());
        register(new DrawerNavigator());
    }

    public void register(@NonNull Navigator navigator) {
        String layout = navigator.name();
        if (layoutNavigatorPairs.containsKey(layout)) {
            Navigator duplicated = layoutNavigatorPairs.get(layout);
            assert duplicated != null;
            throw new IllegalArgumentException("Duplicated layout " + layout + ", which has registered through " + duplicated.getClass().getName());
        }

        for (String action : navigator.supportActions()) {
            if (actionNavigatorPairs.containsKey(action)) {
                Navigator duplicated = actionNavigatorPairs.get(action);
                assert duplicated != null;
                throw new IllegalArgumentException(navigator.getClass().getName() + " 想要注册的 action " + action + " 已经被 " + duplicated.getClass().getName() + " 所注册。");
            }
        }

        layouts.add(layout);
        navigators.add(navigator);
        layoutNavigatorPairs.put(layout, navigator);
        for (String action : navigator.supportActions()) {
            actionNavigatorPairs.put(action, navigator);
        }
    }

    @Nullable
    public Navigator navigatorForAction(@NonNull String action) {
        return actionNavigatorPairs.get(action);
    }

    @Nullable
    public Navigator navigatorForLayout(@NonNull String layout) {
        return layoutNavigatorPairs.get(layout);
    }

    @Nullable
    public String layoutForFragment(@NonNull AwesomeFragment fragment) {
        String tagged = FragmentHelper.getArguments(fragment).getString(Constants.ARG_LAYOUT);
        if (tagged != null && layoutNavigatorPairs.containsKey(tagged)) {
            return tagged;
        }

        for (int i = navigators.size() - 1; i >= 0; i--) {
            Navigator navigator = navigators.get(i);
            if (navigator.handles(fragment)) {
                return navigator.name();
            }
        }

        return null;
    }

    public void setLayoutForFragment(@NonNull String layout, @NonNull AwesomeFragment fragment) {
        FragmentHelper.getArguments(fragment).putString(Constants.ARG_LAYOUT, layout);
    }

    public List<String> allLayouts() {
        return layouts;
    }

    @NonNull
    public List<Navigator> allNavigators() {
        return new ArrayList<>(navigators);
    }
}
