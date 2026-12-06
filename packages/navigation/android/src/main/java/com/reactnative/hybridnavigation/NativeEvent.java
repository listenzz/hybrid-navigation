package com.reactnative.hybridnavigation;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.facebook.react.bridge.NativeModule;
import com.facebook.react.bridge.ReactApplicationContext;
import com.facebook.react.bridge.ReactContext;
import com.facebook.react.module.annotations.ReactModule;

@ReactModule(name = NativeEvent.NAME)
public class NativeEvent extends NativeEventSpec {

	public static final String NAME = "HBDNativeEvent";

	public NativeEvent(ReactApplicationContext reactContext) {
		super(reactContext);
	}

	@Override
	@NonNull
	public String getName() {
		return NAME;
	}

	@Nullable
	public static NativeEvent getInstance() {
		ReactManager reactManager = ReactManager.get();
		ReactContext reactContext = reactManager.getCurrentReactContext();
		if (reactContext == null || !reactContext.hasActiveReactInstance()) {
			return null;
		}
		NativeModule module = reactContext.getNativeModule(NAME);
		return module instanceof NativeEvent nativeEvent ? nativeEvent : null;
	}

}
