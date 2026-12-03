package com.reactnative.hybridnavigation;

import static com.reactnative.hybridnavigation.Constants.ACTION_SET_TAB_ITEM;
import static com.reactnative.hybridnavigation.Constants.ACTION_UPDATE_TAB_BAR;
import static com.reactnative.hybridnavigation.Constants.ARG_ACTION;
import static com.reactnative.hybridnavigation.Constants.ARG_OPTIONS;
import static com.reactnative.hybridnavigation.Parameters.toBundle;
import static com.reactnative.hybridnavigation.Parameters.toList;

import android.app.Activity;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;

import com.facebook.common.logging.FLog;
import com.facebook.react.bridge.Arguments;
import com.facebook.react.bridge.Promise;
import com.facebook.react.bridge.ReactApplicationContext;
import com.facebook.react.bridge.ReactContext;
import com.facebook.react.bridge.ReadableArray;
import com.facebook.react.bridge.ReadableMap;
import com.facebook.react.bridge.UiThreadUtil;
import com.facebook.react.bridge.WritableMap;
import com.facebook.react.module.annotations.ReactModule;
import com.navigation.androidx.AwesomeFragment;
import com.navigation.androidx.FragmentHelper;
import com.navigation.androidx.PresentableActivity;
import com.navigation.androidx.TabBarFragment;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.function.Supplier;

@ReactModule(name = NativeNavigation.NAME)
public class NativeNavigation extends NativeNavigationSpec {
	static final String TAG = "Navigation";
	public static final String NAME = "HBDNativeNavigation";
	private final ReactManager reactManager;

	public NativeNavigation(ReactApplicationContext reactContext, ReactManager reactManager) {
		super(reactContext);
		this.reactManager = reactManager;
		FLog.i(TAG, "NavigationModule#onCreate");
	}

	@Override
	@NonNull
	public String getName() {
		return NAME;
	}

	@Override
	public void invalidate() {
		FLog.i(TAG, "NavigationModule#invalidate");
		UiThreadUtil.runOnUiThread(() -> {
			ReactAppCompatActivity activity = reactManager.getActiveActivity();
			reactManager.invalidate();
			if (activity != null && !activity.isFinishingOrDestroyed()) {
				activity.clearFragments();
			}
		});
	}

	@Override
	protected Map<String, Object> getTypedExportedConstants() {
		HashMap<String, Object> constants = new HashMap<>();
		constants.put("RESULT_OK", Activity.RESULT_OK);
		constants.put("RESULT_CANCEL", Activity.RESULT_CANCELED);
		constants.put("RESULT_BLOCK", -2);
		return constants;
	}

	@Override
	public void startRegisterReactComponent() {
		UiThreadUtil.runOnUiThread(reactManager::startRegisterReactModule);
	}

	@Override
	public void endRegisterReactComponent() {
		UiThreadUtil.runOnUiThread(reactManager::endRegisterReactModule);
	}

	@Override
	public void registerReactComponent(String appKey, ReadableMap options) {
		UiThreadUtil.runOnUiThread(() -> reactManager.registerReactModule(appKey, options));
	}

	@Override
	public void signalFirstRenderComplete(String sceneId) {
		UiThreadUtil.runOnUiThread(() -> {
			ReactAppCompatActivity activity = reactManager.getActiveActivity();
			if (activity == null) {
				return;
			}

			activity.scheduleTaskAtStarted(() -> {
				AwesomeFragment fragment = FragmentHelper.findAwesomeFragment(activity.getSupportFragmentManager(), sceneId);
				if (fragment == null) {
					fragment = reactManager.findPrewarmingFragmentBySceneId(sceneId);
				}
				if (fragment instanceof ReactFragment reactFragment) {
					reactFragment.signalFirstRenderComplete();
				}
			});
		});
	}

	@Override
	public void setRoot(ReadableMap layout, boolean sticky, Promise promise) {
		FLog.i(TAG, "NavigationModule#setRoot isOnUiThread: " + UiThreadUtil.isOnUiThread());
		Navigator.Callback callback = onceCallback(promise);
		UiThreadUtil.runOnUiThread(() -> {
			ReactContext reactContext = getReactApplicationContext();
			if (!reactContext.hasActiveReactInstance()) {
				FLog.w(TAG, "ReactContext hasn't active CatalystInstance, skip action `setRoot`");
				callback.invoke(DispatchResult.fail(DispatchResult.CODE_NOT_READY, "ReactContext has no active ReactInstance."));
				return;
			}

			reactManager.enqueueSetRoot(layout, sticky, callback);
		});
	}

	@Override
	public void setResult(String sceneId, double resultCode, @Nullable ReadableMap data) {
		UiThreadUtil.runOnUiThread(() -> {
			AwesomeFragment fragment = findFragmentBySceneId(sceneId);
			if (fragment != null) {
				fragment.setResult((int) resultCode, Arguments.toBundle(data));
			}
		});
	}

	@Override
	public void dispatch(String sceneId, String action, ReadableMap params, Promise promise) {
		FLog.i(TAG, "NavigationModule#dispatch isOnUiThread: " + UiThreadUtil.isOnUiThread());
		FLog.i(TAG, "NavigationModule#dispatch thread name: " + Thread.currentThread().getName());
		Navigator.Callback callback = onceCallback(promise);
		UiThreadUtil.runOnUiThread(() -> reactManager.enqueueNavigation(sceneId, action, params, callback));
	}

	@Override
	public void currentTab(String sceneId, Promise promise) {
		resolveAtStarted(promise, () -> -1, activity -> {
			AwesomeFragment fragment = findFragmentBySceneId(sceneId);
			if (fragment != null) {
				TabBarFragment tabs = fragment.getTabBarFragment();
				if (tabs != null) {
					return tabs.getSelectedIndex();
				}
			}
			return -1;
		});
	}

	@Override
	public void isStackRoot(String sceneId, Promise promise) {
		resolveAtStarted(promise, () -> false, activity -> {
			AwesomeFragment fragment = findFragmentBySceneId(sceneId);
			return fragment != null && fragment.isStackRoot();
		});
	}

	@Override
	public void findSceneIdByModuleName(String moduleName, Promise promise) {
		resolveWhenReady(promise, () -> null, activity -> {
			String sceneId = reactManager.findSceneIdByModuleName(activity.getSupportFragmentManager(), moduleName);
			FLog.i(TAG, "The sceneId found by " + moduleName + " : " + sceneId);
			return sceneId;
		});
	}

	@Nullable
	private WritableMap buildCurrentRouteMap(@NonNull FragmentManager fragmentManager) {
		HybridFragment current = reactManager.primaryFragment(fragmentManager);
		if (current == null) {
			return null;
		}
		Bundle bundle = new Bundle();
		bundle.putString("moduleName", current.getModuleName());
		bundle.putString("sceneId", current.getSceneId());
		bundle.putString("mode", Navigator.Util.getMode(current));
		bundle.putString("presentingId", resolvePresentingSceneId(current));
		bundle.putInt("requestCode", resolveRequestCode(current));
		return Arguments.fromBundle(bundle);
	}

	@Override
	public void currentRoute(Promise promise) {
		resolveWhenReady(promise, () -> null, activity -> {
			WritableMap route = buildCurrentRouteMap(activity.getSupportFragmentManager());
			if (route == null) {
				FLog.w(TAG, "Can't find primary fragment for currentRoute.");
			}
			return route;
		});
	}

	@Override
	public void routeGraph(Promise promise) {
		resolveWhenReady(promise, Arguments::createArray, activity -> {
			ArrayList<Bundle> graph = reactManager.buildRouteGraph(activity.getSupportFragmentManager());
			return Arguments.fromList(graph);
		});
	}

	@Override
	public void navigationSnapshot(Promise promise) {
		resolveWhenReady(promise, () -> {
			WritableMap empty = Arguments.createMap();
			empty.putDouble("rootGeneration", reactManager.getRootGeneration());
			empty.putNull("currentRoute");
			empty.putArray("layers", Arguments.createArray());
			return empty;
		}, activity -> {
			FragmentManager fragmentManager = activity.getSupportFragmentManager();
			WritableMap snapshot = Arguments.createMap();
			snapshot.putDouble("rootGeneration", reactManager.getRootGeneration());
			WritableMap route = buildCurrentRouteMap(fragmentManager);
			if (route != null) {
				snapshot.putMap("currentRoute", route);
			} else {
				snapshot.putNull("currentRoute");
			}
			ArrayList<Bundle> graph = reactManager.buildRouteGraph(fragmentManager);
			snapshot.putArray("layers", Arguments.fromList(graph));
			return snapshot;
		});
	}

	@Override
	public void setDefaultOptions(ReadableMap options) {
		UiThreadUtil.runOnUiThread(() -> {
			FLog.i(TAG, "NavigationModule#setDefaultOptions");
			Garden.createGlobalStyle(toBundle(options));
		});
	}

	@Override
	public void updateOptions(String sceneId, ReadableMap options) {
		FLog.i(TAG, "update options:" + options);
		UiThreadUtil.runOnUiThread(() -> {
			HybridFragment fragment = findHybridFragmentBySceneId(sceneId);
			if (fragment != null) {
				fragment.updateOptions(options);
			}
		});
	}

	@Override
	public void setBeforeRemoveEnabled(String sceneId, boolean enabled) {
		UiThreadUtil.runOnUiThread(() -> {
			HybridFragment fragment = findHybridFragmentBySceneId(sceneId);
			if (fragment != null) {
				fragment.setBeforeRemoveEnabled(enabled);
			}
		});
	}

	@Override
	public void updateTabBar(String sceneId, ReadableMap item) {
		FLog.i(TAG, "updateTabBar:" + item);
		UiThreadUtil.runOnUiThread(() -> {
			TabBarFragment tabBarFragment = getTabBarFragment(sceneId);
			if (tabBarFragment == null) {
				return;
			}

			Bundle bundle = new Bundle();
			bundle.putString(ARG_ACTION, ACTION_UPDATE_TAB_BAR);
			bundle.putBundle(ARG_OPTIONS, toBundle(item));
			tabBarFragment.updateTabBar(bundle);
		});
	}

	@Override
	public void setTabItem(String sceneId, ReadableArray items) {
		FLog.i(TAG, "setTabItem:" + items);
		UiThreadUtil.runOnUiThread(() -> {
			TabBarFragment tabBarFragment = getTabBarFragment(sceneId);
			if (tabBarFragment == null) {
				return;
			}

			ArrayList<Bundle> rawList = toList(items);
			ArrayList<Bundle> resolvedList = new ArrayList<>(rawList.size());
			for (Bundle item : rawList) {
				if (!item.containsKey("index")) {
					String key = item.getString("key");
					if (key == null) {
						continue;
					}
					int resolvedIndex = ReactTabBarFragment.tabKeys(tabBarFragment).indexOf(key);
					if (resolvedIndex < 0) {
						continue;
					}
					item.putDouble("index", resolvedIndex);
				}
				resolvedList.add(item);
			}
			if (resolvedList.isEmpty()) {
				return;
			}

			Bundle bundle = new Bundle();
			bundle.putString(ARG_ACTION, ACTION_SET_TAB_ITEM);
			bundle.putParcelableArrayList(ARG_OPTIONS, resolvedList);
			tabBarFragment.updateTabBar(bundle);
		});
	}

	private Navigator.Callback onceCallback(@NonNull Promise promise) {
		AtomicBoolean settled = new AtomicBoolean(false);
		return result -> {
			if (settled.compareAndSet(false, true)) {
				promise.resolve(result.toWritableMap());
			}
		};
	}

	private void resolveAtStarted(
		@NonNull Promise promise,
		@NonNull Supplier<Object> fallback,
		@NonNull Function<ReactAppCompatActivity, Object> query
	) {
		AtomicBoolean settled = new AtomicBoolean(false);
		Runnable settleFallback = () -> {
			if (settled.compareAndSet(false, true)) {
				promise.resolve(fallback.get());
			}
		};
		UiThreadUtil.runOnUiThread(() -> {
			ReactAppCompatActivity activity = reactManager.getActiveActivity();
			if (activity == null) {
				settleFallback.run();
				return;
			}
			activity.scheduleTaskAtStarted(() -> {
				Object value = query.apply(activity);
				if (settled.compareAndSet(false, true)) {
					promise.resolve(value);
				}
			}, settleFallback);
		});
	}

	private void resolveWhenReady(
		@NonNull Promise promise,
		@NonNull Supplier<Object> fallback,
		@NonNull Function<ReactAppCompatActivity, Object> query
	) {
		AtomicBoolean settled = new AtomicBoolean(false);
		Runnable settleFallback = () -> {
			if (settled.compareAndSet(false, true)) {
				promise.resolve(fallback.get());
			}
		};
		UiThreadUtil.runOnUiThread(() -> reactManager.runWhenViewHierarchyReady(new NavigationCommandQueue.ReadyTask() {
			@Override
			public void execute(@NonNull ReactAppCompatActivity activity) {
				if (activity.isFinishingOrDestroyed()) {
					settleFallback.run();
					return;
				}
				activity.scheduleTaskAtStarted(() -> {
					Object value = query.apply(activity);
					if (settled.compareAndSet(false, true)) {
						promise.resolve(value);
					}
				}, settleFallback);
			}

			@Override
			public void onCancelled() {
				settleFallback.run();
			}
		}));
	}

	@Nullable
	private String resolvePresentingSceneId(@NonNull AwesomeFragment fragment) {
		AwesomeFragment current = fragment;
		while (current != null) {
			String presentingSceneId = FragmentHelper.getArguments(current).getString(PresentableActivity.ARG_PRESENTING_SCENE_ID);
			if (presentingSceneId != null && !presentingSceneId.isEmpty()) {
				return presentingSceneId;
			}
			current = current.getParentAwesomeFragment();
		}
		return null;
	}

	private int resolveRequestCode(@NonNull AwesomeFragment fragment) {
		AwesomeFragment current = fragment;
		while (current != null) {
			int requestCode = current.getRequestCode();
			if (requestCode != 0) {
				return requestCode;
			}
			current = current.getParentAwesomeFragment();
		}
		return 0;
	}

	@Nullable
	private HybridFragment findHybridFragmentBySceneId(String sceneId) {
		AwesomeFragment fragment = findFragmentBySceneId(sceneId);
		if (fragment instanceof HybridFragment hybridFragment) {
			return hybridFragment;
		}
		return null;
	}

	@Nullable
	private AwesomeFragment findFragmentBySceneId(String sceneId) {
		AwesomeFragment fragment = reactManager.findFragmentBySceneId(sceneId);
		if (fragment == null) {
			FLog.w(TAG, "View hierarchy is not ready or scene not found: " + sceneId);
		}
		return fragment;
	}

	@Nullable
	private TabBarFragment getTabBarFragment(String sceneId) {
		AwesomeFragment fragment = findFragmentBySceneId(sceneId);
		if (fragment != null) {
			return fragment.getTabBarFragment();
		}
		return null;
	}
}
