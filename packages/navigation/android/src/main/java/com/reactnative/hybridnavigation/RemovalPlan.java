package com.reactnative.hybridnavigation;

import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.facebook.react.bridge.Arguments;
import com.facebook.react.bridge.WritableArray;
import com.facebook.react.bridge.WritableMap;

import java.util.Collections;
import java.util.List;

public final class RemovalPlan {

	public static final String STATUS_NOOP = "noop";

	@NonNull
	public final String status;
	@NonNull
	public final List<String> sceneIds;
	@Nullable
	public final String effectiveAction;
	@Nullable
	public final String dismissTarget;

	private RemovalPlan(
		@NonNull String status,
		@NonNull List<String> sceneIds,
		@Nullable String effectiveAction,
		@Nullable String dismissTarget
	) {
		this.status = status;
		this.sceneIds = sceneIds;
		this.effectiveAction = effectiveAction;
		this.dismissTarget = dismissTarget;
	}

	@NonNull
	public static RemovalPlan noop() {
		return new RemovalPlan(STATUS_NOOP, Collections.emptyList(), null, null);
	}

	@NonNull
	public static RemovalPlan fail(@NonNull String status) {
		return new RemovalPlan(status, Collections.emptyList(), null, null);
	}

	@NonNull
	public static RemovalPlan ok(
		@NonNull List<String> sceneIds,
		@Nullable String effectiveAction,
		@Nullable String dismissTarget
	) {
		return new RemovalPlan(DispatchResult.CODE_OK, sceneIds, effectiveAction, dismissTarget);
	}

	@NonNull
	public WritableMap toWritableMap() {
		WritableMap map = Arguments.createMap();
		map.putString("status", status);
		WritableArray ids = Arguments.createArray();
		for (String sceneId : sceneIds) {
			ids.pushString(sceneId);
		}
		map.putArray("sceneIds", ids);
		if (!TextUtils.isEmpty(effectiveAction)) {
			map.putString("effectiveAction", effectiveAction);
		}
		if (!TextUtils.isEmpty(dismissTarget)) {
			map.putString("dismissTarget", dismissTarget);
		}
		return map;
	}
}
