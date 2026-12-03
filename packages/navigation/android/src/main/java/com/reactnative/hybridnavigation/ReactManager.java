package com.reactnative.hybridnavigation;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.UiThread;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.facebook.common.logging.FLog;
import com.facebook.react.ReactHost;
import com.facebook.react.ReactInstanceEventListener;
import com.facebook.react.bridge.Arguments;
import com.facebook.react.bridge.ReactContext;
import com.facebook.react.bridge.ReadableMap;
import com.facebook.react.bridge.WritableMap;
import com.facebook.react.devsupport.interfaces.DevSupportManager;
import com.navigation.androidx.AwesomeFragment;
import com.navigation.androidx.FragmentHelper;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

@UiThread
public class ReactManager {

	public interface ReactModuleRegisterListener {
		void onReactModuleRegisterCompleted();
	}

	public interface ReactBridgeReloadListener {
		void onReload();
	}

	private static final String TAG = "Navigation";

	private static final ReactManager instance = new ReactManager();

	public static ReactManager get() {
		return instance;
	}

	private ReactManager() {
	}

	private final HashMap<String, Class<? extends HybridFragment>> nativeModules = new HashMap<>();
	private final HashMap<String, ReadableMap> reactModules = new HashMap<>();
	private final HashMap<String, WeakReference<ReactFragment>> prewarmingFragments = new HashMap<>();
	private final CopyOnWriteArrayList<ReactModuleRegisterListener> reactModuleRegisterListeners = new CopyOnWriteArrayList<>();
	private final CopyOnWriteArrayList<ReactBridgeReloadListener> reactBridgeReloadListeners = new CopyOnWriteArrayList<>();
	private final NavigatorRegistry navigatorRegistry = new NavigatorRegistry();
	private final NavigationCommandQueue commandQueue = new NavigationCommandQueue(this);

	private ReactHost reactHost;
	@NonNull
	private GlobalStyle globalStyle = new GlobalStyle(new Bundle());
	@Nullable
	private ReadableMap rootLayout;
	@Nullable
	private ReadableMap stickyLayout;

	private boolean reactModuleRegisterCompleted = false;
	private boolean initialized = false;

	public void install(@NonNull ReactHost reactNativeHost) {
		this.setReactHost(reactNativeHost);
		this.initialize();
	}

	public void setReactHost(@NonNull ReactHost reactHost) {
		this.reactHost = reactHost;
	}

	@NonNull
	public ReactHost getReactHost() {
		checkReactHost();
		return reactHost;
	}

	public void initialize() {
		checkReactHost();
		if (initialized) {
			return;
		}
		initialized = true;
		reactHost.addReactInstanceEventListener(new ReactInstanceEventListener() {
			@Override
			public void onReactContextInitialized(@NonNull ReactContext reactContext) {
				FLog.i(TAG, "React instance context initialized.");
				reactBridgeReloadListeners.clear();
				resetStateForReactInit();
			}
		});
		reactHost.start();
	}

	private void checkReactHost() {
		if (reactHost == null) {
			throw new IllegalStateException("Must call ReactManager#install first");
		}
	}

	@Nullable
	public ReactContext getCurrentReactContext() {
		return reactHost.getCurrentReactContext();
	}

	@Nullable
	public DevSupportManager getDevSupportManager() {
		checkReactHost();
		return reactHost.getDevSupportManager();
	}

	// ---- Single Activity & command queue coordination ----

	void attachActivity(@NonNull ReactAppCompatActivity activity) {
		commandQueue.attachActivity(activity);
	}

	boolean detachActivity(@NonNull ReactAppCompatActivity activity) {
		return commandQueue.detachActivity(activity);
	}

	void onActivityResumed(@NonNull ReactAppCompatActivity activity) {
		commandQueue.onActivityResumed(activity);
	}

	@Nullable
	public ReactAppCompatActivity getActiveActivity() {
		return commandQueue.getActiveActivity();
	}

	void setViewHierarchyReady(boolean ready) {
		commandQueue.setViewHierarchyReady(ready);
	}

	long getRootGeneration() {
		return commandQueue.getRootGeneration();
	}

	public int getCommandGeneration() {
		return commandQueue.getCommandGeneration();
	}

	void registerPrewarmingFragment(@NonNull ReactFragment fragment) {
		String sceneId = fragment.getSceneId();
		if (sceneId != null && !sceneId.isEmpty()) {
			prewarmingFragments.put(sceneId, new WeakReference<>(fragment));
		}
	}

	void unregisterPrewarmingFragment(@NonNull ReactFragment fragment) {
		String sceneId = fragment.getSceneId();
		if (sceneId == null || sceneId.isEmpty()) {
			return;
		}
		WeakReference<ReactFragment> ref = prewarmingFragments.get(sceneId);
		if (ref != null) {
			ReactFragment existing = ref.get();
			if (existing == null || existing == fragment) {
				prewarmingFragments.remove(sceneId);
			}
		}
	}

	@Nullable
	ReactFragment findPrewarmingFragmentBySceneId(@NonNull String sceneId) {
		WeakReference<ReactFragment> ref = prewarmingFragments.get(sceneId);
		if (ref == null) {
			return null;
		}
		ReactFragment fragment = ref.get();
		if (fragment == null) {
			prewarmingFragments.remove(sceneId);
		}
		return fragment;
	}

	boolean hasQueuedSetRoot() {
		return commandQueue.hasQueuedSetRoot();
	}

	void drainCommandQueue() {
		commandQueue.drain();
	}

	void installRootFragment(@NonNull ReactAppCompatActivity activity, @NonNull Runnable installAction) {
		commandQueue.installRootFragment(activity, installAction);
	}

	@NonNull
	public GlobalStyle getGlobalStyle() {
		return globalStyle;
	}

	public void setGlobalStyle(@NonNull GlobalStyle style) {
		this.globalStyle = style;
		ReactAppCompatActivity activity = getActiveActivity();
		if (activity != null) {
			activity.inflateStyle();
		}
	}

	void recordRootLayout(@NonNull ReadableMap layout, boolean sticky) {
		if (sticky && stickyLayout == null) {
			stickyLayout = layout;
		}
		rootLayout = layout;
	}

	@Nullable
	ReadableMap getRootLayout() {
		return rootLayout;
	}

	@Nullable
	ReadableMap getStickyLayout() {
		return stickyLayout;
	}

	public void enqueueSetRoot(@NonNull ReadableMap layout, boolean sticky, @NonNull Navigator.Callback callback) {
		commandQueue.enqueueSetRoot(layout, sticky, callback);
	}

	public void enqueueNavigation(
		@NonNull String sceneId,
		@NonNull String action,
		@NonNull ReadableMap extras,
		@NonNull Navigator.Callback callback
	) {
		commandQueue.enqueueNavigation(sceneId, action, extras, callback);
	}

	void runWhenViewHierarchyReady(@NonNull NavigationCommandQueue.ReadyTask task) {
		commandQueue.runWhenViewHierarchyReady(task);
	}

	@Nullable
	public AwesomeFragment findFragmentBySceneId(@NonNull String sceneId) {
		ReactAppCompatActivity activity = getActiveActivity();
		if (activity == null || !commandQueue.isViewHierarchyReady()) {
			return null;
		}
		AwesomeFragment fragment = FragmentHelper.findAwesomeFragment(activity.getSupportFragmentManager(), sceneId);
		if (fragment != null) {
			return fragment;
		}
		return findPrewarmingFragmentBySceneId(sceneId);
	}

	@Nullable
	public String findSceneIdByModuleName(@NonNull FragmentManager fragmentManager, @NonNull String moduleName) {
		List<AwesomeFragment> fragments = FragmentHelper.getFragments(fragmentManager);
		for (int i = fragments.size() - 1; i >= 0; i--) {
			String sceneId = findSceneIdByModuleName(moduleName, fragments.get(i));
			if (sceneId != null) {
				return sceneId;
			}
		}
		return null;
	}

	@Nullable
	private String findSceneIdByModuleName(@NonNull String moduleName, @NonNull AwesomeFragment parent) {
		if (parent instanceof HybridFragment hybridFragment && moduleName.equals(hybridFragment.getModuleName())) {
			return hybridFragment.getSceneId();
		}
		List<AwesomeFragment> children = parent.getChildAwesomeFragments();
		for (int i = children.size() - 1; i >= 0; i--) {
			String sceneId = findSceneIdByModuleName(moduleName, children.get(i));
			if (sceneId != null) {
				return sceneId;
			}
		}
		return null;
	}

	// ---- Module registration ----

	public void registerNativeModule(@NonNull String moduleName, @NonNull Class<? extends HybridFragment> clazz) {
		nativeModules.put(moduleName, clazz);
	}

	public boolean hasNativeModule(@NonNull String moduleName) {
		return nativeModules.containsKey(moduleName);
	}

	@Nullable
	public Class<? extends HybridFragment> nativeModuleClassForName(@NonNull String moduleName) {
		return nativeModules.get(moduleName);
	}

	public void registerReactModule(@NonNull String moduleName, @Nullable ReadableMap options) {
		reactModules.put(moduleName, options);
	}

	public boolean hasReactModule(@NonNull String moduleName) {
		return reactModules.containsKey(moduleName);
	}

	@NonNull
	public ReadableMap reactModuleOptionsForKey(@NonNull String moduleName) {
		ReadableMap map = reactModules.get(moduleName);
		if (map != null) {
			return map;
		}
		return Arguments.createMap();
	}

	public boolean isReactModuleRegisterCompleted() {
		return reactModuleRegisterCompleted;
	}

	public void setReactModuleRegisterCompleted(boolean reactModuleRegisterCompleted) {
		this.reactModuleRegisterCompleted = reactModuleRegisterCompleted;
	}

	public void startRegisterReactModule() {
		FLog.i(TAG, "ReactManager#startRegisterReactModule");
		reactModules.clear();
		setReactModuleRegisterCompleted(false);
	}

	public void endRegisterReactModule() {
		setReactModuleRegisterCompleted(true);
		FLog.i(TAG, "ReactManager#endRegisterReactModule");
		for (ReactModuleRegisterListener listener : reactModuleRegisterListeners) {
			listener.onReactModuleRegisterCompleted();
		}
	}

	public void addReactModuleRegisterListener(@NonNull ReactModuleRegisterListener listener) {
		reactModuleRegisterListeners.add(listener);
	}

	public void removeReactModuleRegisterListener(@NonNull ReactModuleRegisterListener listener) {
		reactModuleRegisterListeners.remove(listener);
	}

	public void addReactBridgeReloadListener(@NonNull ReactBridgeReloadListener listener) {
		reactBridgeReloadListeners.addIfAbsent(listener);
	}

	public void removeReactBridgeReloadListener(@NonNull ReactBridgeReloadListener listener) {
		reactBridgeReloadListeners.remove(listener);
	}

	public void invalidate() {
		prewarmingFragments.clear();
		invokeReloadListeners();
		setReactModuleRegisterCompleted(false);
		commandQueue.invalidate("Navigation host was invalidated.");
	}

	private void resetStateForReactInit() {
		prewarmingFragments.clear();
		rootLayout = null;
		stickyLayout = null;
		commandQueue.invalidate("React context reinitialized.");
	}

	private void invokeReloadListeners() {
		for (ReactBridgeReloadListener listener : reactBridgeReloadListeners) {
			listener.onReload();
		}
	}

	// ---- Route graph & primary fragment ----

	@NonNull
	public ArrayList<Bundle> buildRouteGraph(@NonNull FragmentManager fragmentManager) {
		ArrayList<Bundle> root = new ArrayList<>();
		List<AwesomeFragment> fragments = FragmentHelper.getFragments(fragmentManager);
		for (int i = 0; i < fragments.size(); i++) {
			AwesomeFragment fragment = fragments.get(i);
			Bundle bundle = buildRouteGraph(fragment);
			if (bundle != null) {
				root.add(bundle);
			}
		}
		return root;
	}

	@Nullable
	public Bundle buildRouteGraph(@NonNull AwesomeFragment fragment) {
		String layout = navigatorRegistry.layoutForFragment(fragment);
		if (layout == null) {
			return null;
		}

		Navigator navigator = navigatorRegistry.navigatorForLayout(layout);
		if (navigator != null) {
			return navigator.buildRouteGraph(fragment);
		}

		return null;
	}

	@Nullable
	public HybridFragment primaryFragment(@NonNull FragmentManager fragmentManager) {
		Fragment fragment = fragmentManager.findFragmentById(android.R.id.content);
		if (fragment instanceof AwesomeFragment) {
			return primaryFragment((AwesomeFragment) fragment);
		}

		return null;
	}

	@Nullable
	public HybridFragment primaryFragment(@Nullable AwesomeFragment fragment) {
		if (fragment == null) {
			return null;
		}

		if (fragment.definesPresentationContext()) {
			AwesomeFragment presented = fragment.getPresentedFragment();
			if (presented != null) {
				return primaryFragment(presented);
			}
		}

		String layout = navigatorRegistry.layoutForFragment(fragment);
		if (layout == null) {
			return null;
		}

		Navigator navigator = navigatorRegistry.navigatorForLayout(layout);
		if (navigator != null) {
			return navigator.primaryFragment(fragment);
		}

		return null;
	}

	public void handleNavigation(
		@NonNull AwesomeFragment target,
		@NonNull String action,
		@NonNull ReadableMap extras,
		@NonNull Navigator.Callback callback
	) {
		Navigator navigator = navigatorRegistry.navigatorForAction(action);
		if (navigator != null) {
			navigator.handleNavigation(target, action, extras, callback);
		} else {
			callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "No navigator registered for action: " + action));
		}
	}

	// ---- Fragment factory ----

	@Nullable
	public AwesomeFragment createFragment(@Nullable ReadableMap layout) {
		if (layout == null) {
			return null;
		}

		List<String> layouts = navigatorRegistry.allLayouts();
		for (String name : layouts) {
			if (!layout.hasKey(name)) {
				continue;
			}

			Navigator navigator = navigatorRegistry.navigatorForLayout(name);
			if (navigator == null) {
				continue;
			}

			AwesomeFragment fragment = navigator.createFragment(layout);
			if (fragment != null) {
				navigatorRegistry.setLayoutForFragment(name, fragment);
			}
			return fragment;
		}

		throw new IllegalArgumentException("找不到可以处理 " + layout + " 的 navigator, 你是否忘了注册？");
	}

	@NonNull
	public HybridFragment createFragment(@NonNull String moduleName) {
		return createFragment(moduleName, null, null);
	}

	@NonNull
	public HybridFragment createFragment(@NonNull String moduleName, @Nullable Bundle props, @Nullable Bundle options) {
		if (getCurrentReactContext() == null) {
			throw new IllegalStateException("current react context is null.");
		}

		if (!isReactModuleRegisterCompleted()) {
			throw new IllegalStateException("模块还没有注册完，不能执行此操作");
		}

		HybridFragment fragment = newFragment(moduleName);

		Bundle args = FragmentHelper.getArguments(fragment);
		args.putBundle(Constants.ARG_PROPS, notNull(props));
		args.putBundle(Constants.ARG_OPTIONS, mergeOptions(moduleName, notNull(options)));
		args.putString(Constants.ARG_MODULE_NAME, moduleName);

		fragment.setArguments(args);

		return fragment;
	}

	private Bundle notNull(@Nullable Bundle bundle) {
		if (bundle == null) {
			return new Bundle();
		}
		return bundle;
	}

	private Bundle mergeOptions(@NonNull String moduleName, @NonNull Bundle options) {
		if (!hasReactModule(moduleName)) {
			return options;
		}

		ReadableMap readableMap = reactModuleOptionsForKey(moduleName);
		WritableMap writableMap = Arguments.createMap();
		writableMap.merge(readableMap);
		writableMap.merge(Arguments.fromBundle(options));
		return Arguments.toBundle(writableMap);
	}

	@NonNull
	private HybridFragment newFragment(@NonNull String moduleName) {
		if (hasReactModule(moduleName)) {
			return new ReactFragment();
		}

		Class<? extends HybridFragment> fragmentClass = nativeModuleClassForName(moduleName);
		if (fragmentClass == null) {
			throw new IllegalArgumentException("未能找到名为 " + moduleName + " 的模块，你是否忘了注册？");
		}

		try {
			return fragmentClass.getDeclaredConstructor().newInstance();
		} catch (Exception e) {
			throw new IllegalArgumentException("无法创建名为 " + moduleName + " 的模块。");
		}
	}

	public void registerNavigator(@NonNull Navigator navigator) {
		navigatorRegistry.register(navigator);
	}

	public interface MemoryWatcher {
		void watch(Object object);
	}

	private MemoryWatcher memoryWatcher = null;

	public void setMemoryWatcher(MemoryWatcher memoryWatcher) {
		this.memoryWatcher = memoryWatcher;
	}

	public void watchMemory(Object object) {
		if (memoryWatcher != null) {
			memoryWatcher.watch(object);
		}
	}
}
