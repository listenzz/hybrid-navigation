package com.reactnative.hybridnavigation;

import android.content.pm.ActivityInfo;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

public enum ScreenOrientation {
	PORTRAIT("portrait", ActivityInfo.SCREEN_ORIENTATION_PORTRAIT),
	LANDSCAPE("landscape", ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE),
	AUTO("auto", ActivityInfo.SCREEN_ORIENTATION_FULL_USER);

	private final String value;
	private final int activityInfoOrientation;

	ScreenOrientation(@NonNull String value, int activityInfoOrientation) {
		this.value = value;
		this.activityInfoOrientation = activityInfoOrientation;
	}

	@NonNull
	public String getValue() {
		return value;
	}

	public int getActivityInfoOrientation() {
		return activityInfoOrientation;
	}

	@Nullable
	public static ScreenOrientation fromString(@Nullable String raw) {
		if (raw == null) {
			return null;
		}
		return switch (raw) {
			case "portrait" -> PORTRAIT;
			case "landscape" -> LANDSCAPE;
			case "auto" -> AUTO;
			default -> null;
		};
	}
}
