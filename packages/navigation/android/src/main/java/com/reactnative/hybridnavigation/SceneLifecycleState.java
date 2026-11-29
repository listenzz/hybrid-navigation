package com.reactnative.hybridnavigation;

import androidx.annotation.NonNull;

public enum SceneLifecycleState {
	CREATED("created"),
	VISIBLE("visible"),
	INVISIBLE("invisible"),
	DESTROYED("destroyed");

	private final String wireValue;

	SceneLifecycleState(@NonNull String wireValue) {
		this.wireValue = wireValue;
	}

	@NonNull
	public String getWireValue() {
		return wireValue;
	}
}
