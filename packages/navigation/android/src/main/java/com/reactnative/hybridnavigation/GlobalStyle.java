package com.reactnative.hybridnavigation;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.facebook.common.logging.FLog;
import com.navigation.androidx.BarStyle;
import com.navigation.androidx.Style;

import java.util.Objects;

public class GlobalStyle {

    private static final String TAG = "Navigation";
    private static final int DEFAULT_TAB_BAR_SHADOW_COLOR = Color.parseColor("#F0F0F0");

    private final Bundle options;
    private final ScreenOrientation defaultOrientation;
    private final boolean injectInitialMetrics;

    public GlobalStyle(@Nullable Bundle options) {
        this.options = options != null ? new Bundle(options) : new Bundle();
        ScreenOrientation parsed = ScreenOrientation.fromString(this.options.getString("orientation"));
        this.defaultOrientation = parsed != null ? parsed : ScreenOrientation.PORTRAIT;
        this.injectInitialMetrics = this.options.getBoolean("injectInitialMetrics", false);
    }

    public boolean isInjectInitialMetrics() {
        return injectInitialMetrics;
    }

    @NonNull
    public Bundle getOptions() {
        return new Bundle(options);
    }

    @NonNull
    public ScreenOrientation getDefaultOrientation() {
        return defaultOrientation;
    }

    public void inflateStyle(Context context, Style style) {
        if (options == null) {
            FLog.w(TAG, "Style options is null");
            return;
        }

        Integer screenBackgroundColor = Utils.parseColorOrNull(options.getString("screenBackgroundColor"));
        style.setScreenBackgroundColor(screenBackgroundColor != null ? screenBackgroundColor : Color.WHITE);

        String statusBarStyle = options.getString("statusBarStyle");
        if (statusBarStyle != null) {
            style.setStatusBarStyle(statusBarStyle.equals("dark-content") ? BarStyle.DarkContent : BarStyle.LightContent);
        } else {
            style.setStatusBarStyle(BarStyle.DarkContent);
        }

        boolean displayCutout = options.getBoolean("displayCutoutWhenLandscapeAndroid", true);
        style.setDisplayCutoutWhenLandscape(displayCutout);

        Integer navigationBarColor = Utils.parseColorOrNull(options.getString("navigationBarColorAndroid"));
        style.setNavigationBarColor(navigationBarColor != null ? navigationBarColor : Style.INVALID_COLOR);

        // --------- tabBar ------------
        String tabBarBackgroundColor = options.getString("tabBarBackgroundColor");
        style.setTabBarBackgroundColor(tabBarBackgroundColor != null ? tabBarBackgroundColor : "#FFFFFF");

        String tabBarItemSelectedColor = options.getString("tabBarItemSelectedColor");
        style.setTabBarItemColor(Objects.requireNonNullElse(tabBarItemSelectedColor, "#FF5722"));

        String tabBarItemNormalColor = options.getString("tabBarItemNormalColor");
        style.setTabBarUnselectedItemColor(Objects.requireNonNullElse(tabBarItemNormalColor, "#666666"));

        Bundle shadowImage = options.getBundle("tabBarShadowImage");
        if (shadowImage != null) {
            setTabBarShadowImage(context, style, shadowImage);
        } else {
            style.setTabBarShadow(new ColorDrawable(DEFAULT_TAB_BAR_SHADOW_COLOR));
        }

        String badgeColor = options.getString("tabBarBadgeColor");
        style.setTabBarBadgeColor(badgeColor != null ? badgeColor : "#FF3B30");
    }

    private void setTabBarShadowImage(@NonNull Context context, @NonNull Style style, @NonNull Bundle shadowImage) {
        style.setTabBarShadow(Utils.createTabBarShadow(context, shadowImage));
    }
}
