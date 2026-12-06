package com.reactnative.hybridnavigation;

import static com.reactnative.hybridnavigation.Constants.ARG_OPTIONS;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.navigation.androidx.AwesomeFragment;
import com.navigation.androidx.FragmentHelper;
import com.navigation.androidx.StackFragment;
import com.navigation.androidx.Style;
import com.navigation.androidx.TabBarFragment;
import com.navigation.androidx.TabBarProvider;
import com.navigation.androidx.TransitionAnimation;

import java.util.ArrayList;
import java.util.List;

public class ReactTabBarFragment extends TabBarFragment {

	private static final String SAVED_OPTIONS = "hybrid_options";

	private final ReactManager reactManager = ReactManager.get();

	@Override
	public void onCreate(@Nullable Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		if (savedInstanceState != null) {
			options = savedInstanceState.getBundle(SAVED_OPTIONS);
		}
	}

	@Override
	public void onDestroy() {
		super.onDestroy();
		reactManager.watchMemory(this);
	}

	@Override
	public void onSaveInstanceState(@NonNull Bundle outState) {
		super.onSaveInstanceState(outState);
		outState.putBundle(SAVED_OPTIONS, options);
	}

	private final static TransitionAnimation FadeShort = new TransitionAnimation(R.anim.nav_fade_in_short, R.anim.nav_fade_out_short, R.anim.nav_fade_in_short, R.anim.nav_fade_out_short);
	private final static TransitionAnimation DelayShort = new TransitionAnimation(R.anim.nav_delay_short, R.anim.nav_delay_short, R.anim.nav_delay_short, R.anim.nav_delay_short);

	@Override
	protected void setPresentAnimation(AwesomeFragment current, AwesomeFragment previous) {
		if (shouldImproveTransitionForReact(current)) {
			improveTransitionForReact(current, previous);
		} else {
			super.setPresentAnimation(current, previous);
		}
	}

	private boolean shouldImproveTransitionForReact(AwesomeFragment current) {
		ReactFragment reactFragment = Utils.findReactFragment(current);
		return reactFragment != null && !reactFragment.isFirstRenderCompleted();
	}

	private void improveTransitionForReact(AwesomeFragment current, AwesomeFragment previous) {
		List<AwesomeFragment> children = getChildAwesomeFragments();
		if (children.indexOf(current) > children.indexOf(previous)) {
			current.setAnimation(FadeShort);
			previous.setAnimation(DelayShort);
		} else {
			current.setAnimation(TransitionAnimation.None);
			previous.setAnimation(FadeShort);
		}
	}

	@Override
	protected void onCustomStyle(@NonNull Style style) {
		super.onCustomStyle(style);
		Bundle options = getOptions();
		String tabBarBackgroundColor = options.getString("tabBarBackgroundColor");
		if (tabBarBackgroundColor != null) {
			style.setTabBarBackgroundColor(tabBarBackgroundColor);
		}

		String tabBarItemColor = options.getString("tabBarItemSelectedColor");
		String tabBarUnselectedItemColor = options.getString("tabBarItemNormalColor");

		if (tabBarItemColor != null) {
			style.setTabBarItemColor(tabBarItemColor);
		}

		if (tabBarUnselectedItemColor != null) {
			style.setTabBarUnselectedItemColor(tabBarUnselectedItemColor);
		}

		Bundle shadowImage = options.getBundle("tabBarShadowImage");
		if (shadowImage != null) {
			style.setTabBarShadow(Utils.createTabBarShadow(requireContext(), shadowImage));
		}
	}

	@Override
	protected TabBarProvider createDefaultTabBarProvider() {
		return new ReactTabBarProvider();
	}

	public static ArrayList<String> tabKeys(TabBarFragment tabs) {
		ArrayList<String> keys = new ArrayList<>();
		for (AwesomeFragment child : tabs.getChildAwesomeFragments()) {
			while (child instanceof StackFragment stack) {
				child = stack.getRootFragment();
			}
			Bundle item = child instanceof HybridFragment screen ? screen.getOptions().getBundle("tabItem") : null;
			String key = item != null ? item.getString("key") : null;
			keys.add(key == null || key.isEmpty() ? null : key);
		}
		return keys;
	}

	private Bundle options;

	@NonNull
	public Bundle getOptions() {
		if (options == null) {
			Bundle args = FragmentHelper.getArguments(this);
			options = args.getBundle(ARG_OPTIONS);
			if (options == null) {
				options = new Bundle();
			}
		}
		return options;
	}

	public void setOptions(@NonNull Bundle options) {
		this.options = options;
	}

	public Style getStyle() {
		return mStyle;
	}

	void applyGlobalStyle(@NonNull GlobalStyle globalStyle) {
		if (!isAdded()) {
			return;
		}
		Style style = ensureStyle();
		if (style == null) {
			return;
		}
		globalStyle.inflateStyle(requireContext(), style);
		View tabBarView = getTabBar();
		if (!(tabBarView instanceof com.navigation.androidx.TabBar tabBar)) {
			return;
		}
		if (style.getTabBarBackgroundColor() != null) {
			tabBar.setBarBackgroundColor(style.getTabBarBackgroundColor());
		}
		if (style.getTabBarItemColor() != null) {
			tabBar.setSelectedItemColor(style.getTabBarItemColor());
		}
		if (style.getTabBarUnselectedItemColor() != null) {
			tabBar.setUnselectedItemColor(style.getTabBarUnselectedItemColor());
		}
		if (style.getTabBarBadgeColor() != null) {
			tabBar.setBadgeColor(style.getTabBarBadgeColor());
		}
		tabBar.setShadowDrawable(style.getTabBarShadow());
		tabBar.initialise(tabBar.getCurrentSelectedPosition());
		setNeedsNavigationBarAppearanceUpdate();
	}

}
