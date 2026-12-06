package com.reactnative.hybridnavigation;

import static com.reactnative.hybridnavigation.Parameters.mergeOptions;
import static com.reactnative.hybridnavigation.Parameters.toBundle;

import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;

import com.facebook.react.bridge.ReadableMap;
import com.navigation.androidx.BarStyle;
import com.navigation.androidx.PresentationStyle;
import com.navigation.androidx.Style;

public class Garden {

	static void createGlobalStyle(Bundle options) {
		ReactManager.get().setGlobalStyle(new GlobalStyle(options != null ? options : new Bundle()));
	}

	@NonNull
	static GlobalStyle getGlobalStyle() {
		return ReactManager.get().getGlobalStyle();
	}

	private final HybridFragment fragment;

	private final Style style;

	boolean backInteractive = true;

	Garden(@NonNull HybridFragment fragment, Style style) {
		this.fragment = fragment;
		this.style = style;

		Bundle options = fragment.getOptions();

		Integer screenColor = Utils.parseColorOrNull(options.getString("screenBackgroundColor"));
		if (screenColor != null) {
			style.setScreenBackgroundColor(screenColor);
		}

		applyOptions(options);
	}

	private void applyOptions(@NonNull Bundle options) {
		String statusBarStyle = options.getString("statusBarStyle");
		if (statusBarStyle != null) {
			if (statusBarStyle.equals("dark-content")) {
				style.setStatusBarStyle(BarStyle.DarkContent);
			} else {
				style.setStatusBarStyle(BarStyle.LightContent);
			}
		}

		Integer navigationBarColor = Utils.parseColorOrNull(options.getString("navigationBarColorAndroid"));
		if (navigationBarColor != null) {
			style.setNavigationBarColor(navigationBarColor);
		}

		if (options.get("navigationBarHiddenAndroid") != null) {
			style.setNavigationBarHidden(options.getBoolean("navigationBarHiddenAndroid"));
		}

		if (options.get("displayCutoutWhenLandscapeAndroid") != null) {
			style.setDisplayCutoutWhenLandscape(options.getBoolean("displayCutoutWhenLandscapeAndroid"));
		}

		if (options.get("statusBarHidden") != null) {
			style.setStatusBarHidden(options.getBoolean("statusBarHidden"));
		}

		if (options.get("backInteractive") != null) {
			this.backInteractive = options.getBoolean("backInteractive");
		}
	}

	void updateOptions(@NonNull ReadableMap readableMap) {
		Bundle patches = toBundle(readableMap);
		applyOptions(patches);
		fragment.setOptions(mergeOptions(fragment.getOptions(), patches));

		if (readableMap.hasKey("screenBackgroundColor")) {
			Integer parsedColor = Utils.parseColorOrNull(patches.getString("screenBackgroundColor"));
			if (parsedColor != null) {
				int appliedColor = (fragment.getPresentationStyle() == PresentationStyle.OverFullScreen && Color.alpha(parsedColor) == 255)
					? Color.TRANSPARENT
					: parsedColor;
				style.setScreenBackgroundColor(appliedColor);
				View root = fragment.getView();
				if (root != null) {
					root.setBackground(new ColorDrawable(appliedColor));
				}
			}
		}

		if (shouldUpdateStatusBar(readableMap)) {
			fragment.setNeedsStatusBarAppearanceUpdate();
		}

		if (readableMap.hasKey("displayCutoutWhenLandscapeAndroid")) {
			fragment.setNeedsLayoutInDisplayCutoutModeUpdate();
		}

		if (shouldUpdateNavigationBar(readableMap)) {
			fragment.setNeedsNavigationBarAppearanceUpdate();
		}

		if (readableMap.hasKey("backInteractive")) {
			fragment.setNeedsBackPressedCallbackUpdate();
		}

		if (readableMap.hasKey("orientation")) {
			fragment.notifyOrientationOptionsUpdated();
		}
	}

	private boolean shouldUpdateStatusBar(@NonNull ReadableMap readableMap) {
		String[] keys = new String[]{"statusBarStyle", "statusBarHidden", "displayCutoutWhenLandscapeAndroid"};
		for (String key : keys) {
			if (readableMap.hasKey(key)) {
				return true;
			}
		}
		return false;
	}

	private boolean shouldUpdateNavigationBar(@NonNull ReadableMap readableMap) {
		String[] keys = new String[]{"navigationBarColorAndroid", "navigationBarHiddenAndroid", "screenBackgroundColor"};
		for (String key : keys) {
			if (readableMap.hasKey(key)) {
				return true;
			}
		}
		return false;
	}
}
