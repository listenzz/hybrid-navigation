package com.reactnative.hybridnavigation;

import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.facebook.react.bridge.Arguments;
import com.facebook.react.bridge.WritableMap;

public final class DispatchResult {

	public static final String CODE_OK = "ok";
	public static final String CODE_INTERCEPTED = "intercepted";
	public static final String CODE_SCENE_NOT_FOUND = "scene_not_found";
	public static final String CODE_ALREADY_PRESENTING = "already_presenting";
	public static final String CODE_COVERED = "covered";
	public static final String CODE_NOT_READY = "not_ready";
	public static final String CODE_SUPERSEDED = "superseded";
	public static final String CODE_INVALID_ACTION = "invalid_action";
	public static final String CODE_HOST_UNAVAILABLE = "host_unavailable";

	public final boolean ok;
	@NonNull
	public final String code;
	@Nullable
	public final String message;

	private DispatchResult(boolean ok, @NonNull String code, @Nullable String message) {
		this.ok = ok;
		this.code = code;
		this.message = message;
	}

	@NonNull
	public static DispatchResult ok() {
		return new DispatchResult(true, CODE_OK, null);
	}

	@NonNull
	public static DispatchResult fail(@NonNull String code) {
		return new DispatchResult(false, code, null);
	}

	@NonNull
	public static DispatchResult fail(@NonNull String code, @Nullable String message) {
		return new DispatchResult(false, code, message);
	}

	@NonNull
	public WritableMap toWritableMap() {
		WritableMap map = Arguments.createMap();
		map.putBoolean("ok", ok);
		map.putString("code", code);
		if (!TextUtils.isEmpty(message)) {
			map.putString("message", message);
		}
		return map;
	}
}
