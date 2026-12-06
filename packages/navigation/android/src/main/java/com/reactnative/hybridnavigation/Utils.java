package com.reactnative.hybridnavigation;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.facebook.common.logging.FLog;
import com.navigation.androidx.DrawableUtils;

import java.util.List;

public class Utils {

    private static final String TAG = "Navigation";

    @Nullable
    public static Integer parseColorOrNull(@Nullable String color) {
        if (color == null || color.isEmpty()) {
            return null;
        }
        try {
            return Color.parseColor(color);
        } catch (IllegalArgumentException e) {
            FLog.w(TAG, "Invalid color string: " + color);
            return null;
        }
    }

    public static Drawable createTabBarShadow(Context context, Bundle shadowImage) {
        Bundle image = shadowImage.getBundle("image");
        if (image != null) {
            return createImageShadow(context, image);
        }

        Integer parsed = parseColorOrNull(shadowImage.getString("color"));
        if (parsed != null) {
            return new ColorDrawable(parsed);
        }

        return new ColorDrawable();
    }

    public static void loadTabBarShadow(@NonNull Context context, @NonNull Bundle shadowImage, @NonNull DrawableUtils.Callback callback) {
        Bundle image = shadowImage.getBundle("image");
        if (image == null) {
            return;
        }
        String uri = image.getString("uri");
        if (uri == null || !DrawableUtils.isRemoteUri(uri)) {
            return;
        }
        DrawableUtils.loadFromUri(context, uri, drawable -> {
            if (drawable instanceof BitmapDrawable bitmapDrawable) {
                bitmapDrawable.setTileModeX(Shader.TileMode.REPEAT);
            }
            callback.onLoaded(drawable);
        });
    }

    @Nullable
    private static Drawable createImageShadow(Context context, Bundle image) {
        String uri = image.getString("uri");
        if (uri == null) {
            return new ColorDrawable();
        }

        Drawable drawable = DrawableUtils.fromUri(context, uri);
        if (drawable instanceof BitmapDrawable bitmapDrawable) {
            bitmapDrawable.setTileModeX(Shader.TileMode.REPEAT);
        }
        return drawable;
    }

    @Nullable
    public static ReactFragment findReactFragment(@NonNull Fragment fragment) {
        if (fragment instanceof ReactFragment) {
            return (ReactFragment) fragment;
        }

        if (!fragment.isAdded()) {
            return null;
        }

        FragmentManager fragmentManager = fragment.getChildFragmentManager();
        Fragment primaryFragment = fragmentManager.getPrimaryNavigationFragment();
        if (primaryFragment != null) {
            return findReactFragment(primaryFragment);
        }

        List<Fragment> fragments = fragmentManager.getFragments();
        int count = fragments.size();
        if (count > 0) {
            Fragment topFragment = fragments.get(count - 1);
            return findReactFragment(topFragment);
        }

        return null;
    }
}
