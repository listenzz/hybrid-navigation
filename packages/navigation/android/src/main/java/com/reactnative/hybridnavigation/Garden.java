package com.reactnative.hybridnavigation;

import static com.reactnative.hybridnavigation.Parameters.mergeOptions;
import static com.reactnative.hybridnavigation.Parameters.toBundle;

import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;

import androidx.annotation.NonNull;

import com.facebook.react.bridge.ReadableMap;
import com.navigation.androidx.BarStyle;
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

		String screenColor = options.getString("screenBackgroundColor");
		if (!TextUtils.isEmpty(screenColor)) {
			style.setScreenBackgroundColor(Color.parseColor(screenColor));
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

		String navigationBarColor = options.getString("navigationBarColorAndroid");
		if (!TextUtils.isEmpty(navigationBarColor)) {
			style.setNavigationBarColor(Color.parseColor(navigationBarColor));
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

		if (readableMap.hasKey("screenBackgroundColor")) {
			String color = readableMap.getString("screenBackgroundColor");
			if (!TextUtils.isEmpty(color)) {
				int parsedColor = Color.parseColor(color);
				style.setScreenBackgroundColor(parsedColor);
				View root = fragment.getView();
				if (root != null) {
					root.setBackground(new ColorDrawable(parsedColor));
				}
			}
		}

		if (shouldUpdateStatusBar(readableMap)) {
			fragment.setNeedsStatusBarAppearanceUpdate();
		}

		if (shouldUpdateNavigationBar(readableMap)) {
			fragment.setNeedsNavigationBarAppearanceUpdate();
		}

		if (readableMap.hasKey("backInteractive")) {
			fragment.setNeedsBackPressedCallbackUpdate();
		}

		Bundle options = mergeOptions(fragment.getOptions(), patches);
		fragment.setOptions(options);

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
