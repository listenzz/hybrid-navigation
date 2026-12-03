package com.reactnative.hybridnavigation;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;

import com.facebook.common.logging.FLog;
import com.facebook.react.bridge.ReactContext;
import com.facebook.react.bridge.ReadableMap;
import com.navigation.androidx.AwesomeFragment;
import com.navigation.androidx.FragmentHelper;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

final class NavigationCommandQueue {

	interface ReadyTask {
		void execute(@NonNull ReactAppCompatActivity activity);

		void onCancelled();
	}

	private enum CommandType {
		DISPATCH,
		SET_ROOT
	}

	private static final class Command {
		final CommandType type;
		@Nullable
		final String sceneId;
		@Nullable
		final String action;
		@Nullable
		final ReadableMap extras;
		@Nullable
		final ReadableMap layout;
		final boolean sticky;
		@Nullable
		Navigator.Callback callback;

		private Command(
			@NonNull CommandType type,
			@Nullable String sceneId,
			@Nullable String action,
			@Nullable ReadableMap extras,
			@Nullable ReadableMap layout,
			boolean sticky,
			@Nullable Navigator.Callback callback
		) {
			this.type = type;
			this.sceneId = sceneId;
			this.action = action;
			this.extras = extras;
			this.layout = layout;
			this.sticky = sticky;
			this.callback = callback;
		}

		static Command dispatch(
			@NonNull String sceneId,
			@NonNull String action,
			@NonNull ReadableMap extras,
			@NonNull Navigator.Callback callback
		) {
			return new Command(CommandType.DISPATCH, sceneId, action, extras, null, false, callback);
		}

		static Command setRoot(
			@NonNull ReadableMap layout,
			boolean sticky,
			@NonNull Navigator.Callback callback
		) {
			return new Command(CommandType.SET_ROOT, null, null, null, layout, sticky, callback);
		}
	}

	private static final String TAG = "Navigation";
	private static final long COMMAND_TIMEOUT_MS = 3000L;

	private final ReactManager reactManager;
	private final Handler mainHandler = new Handler(Looper.getMainLooper());
	private final ArrayDeque<Command> commands = new ArrayDeque<>();
	private final ArrayDeque<ReadyTask> readyTasks = new ArrayDeque<>();

	@Nullable
	private ReactAppCompatActivity currentActivity;
	private boolean viewHierarchyReady = false;
	private boolean flushingReadyTasks = false;
	private boolean executingCommand = false;
	private int commandGeneration = 0;
	private long rootGeneration = 0;
	@Nullable
	private Command activeCommand;
	@Nullable
	private Runnable activeTimeoutRunnable;
	@Nullable
	private Navigator.Callback pendingInstallSetRootCallback;
	@Nullable
	private Navigator.Callback activeSetRootCallback;

	NavigationCommandQueue(@NonNull ReactManager reactManager) {
		this.reactManager = reactManager;
	}

	void attachActivity(@NonNull ReactAppCompatActivity activity) {
		this.currentActivity = activity;
		this.viewHierarchyReady = false;
	}

	boolean detachActivity(@NonNull ReactAppCompatActivity activity) {
		if (this.currentActivity == activity) {
			this.currentActivity = null;
			invalidate("Navigation host was destroyed.");
			return true;
		}
		return false;
	}

	@Nullable
	ReactAppCompatActivity getActiveActivity() {
		if (currentActivity != null && !currentActivity.isFinishingOrDestroyed()) {
			return currentActivity;
		}
		return null;
	}

	void onActivityResumed(@NonNull ReactAppCompatActivity activity) {
		if (currentActivity != activity) {
			return;
		}
		drain();
		if (viewHierarchyReady) {
			flushReadyTasks();
		}
	}

	boolean isViewHierarchyReady() {
		return viewHierarchyReady && getActiveActivity() != null;
	}

	long getRootGeneration() {
		return rootGeneration;
	}

	int getCommandGeneration() {
		return commandGeneration;
	}

	void setViewHierarchyReady(boolean ready) {
		viewHierarchyReady = ready;
		if (ready) {
			flushReadyTasks();
		}
	}

	boolean hasQueuedSetRoot() {
		if (activeCommand != null && activeCommand.type == CommandType.SET_ROOT) {
			return true;
		}
		for (Command command : commands) {
			if (command.type == CommandType.SET_ROOT) {
				return true;
			}
		}
		return false;
	}

	void runWhenViewHierarchyReady(@NonNull ReadyTask task) {
		readyTasks.add(task);
		if (isViewHierarchyReady()) {
			flushReadyTasks();
		}
	}

	private void flushReadyTasks() {
		ReactAppCompatActivity activity = getActiveActivity();
		if (!viewHierarchyReady || flushingReadyTasks || activity == null) {
			return;
		}

		flushingReadyTasks = true;
		try {
			while (viewHierarchyReady && !readyTasks.isEmpty()) {
				ReactAppCompatActivity current = getActiveActivity();
				if (current == null) {
					break;
				}
				ReadyTask task = readyTasks.poll();
				if (task != null) {
					task.execute(current);
				}
			}
		} finally {
			flushingReadyTasks = false;
		}
	}

	void enqueueNavigation(
		@NonNull String sceneId,
		@NonNull String action,
		@NonNull ReadableMap extras,
		@NonNull Navigator.Callback callback
	) {
		if (getActiveActivity() == null) {
			callback.invoke(DispatchResult.fail(DispatchResult.CODE_HOST_UNAVAILABLE, "Navigation host is unavailable."));
			return;
		}
		commands.add(Command.dispatch(sceneId, action, extras, callback));
		drain();
	}

	void enqueueSetRoot(
		@NonNull ReadableMap layout,
		boolean sticky,
		@NonNull Navigator.Callback callback
	) {
		supersedeQueuedCommands(false, "Navigation command was superseded by a newer setRoot call.");
		commands.add(Command.setRoot(layout, sticky, callback));
		drain();
	}

	void drain() {
		ReactAppCompatActivity activity = getActiveActivity();
		if (executingCommand || commands.isEmpty() || activity == null) {
			return;
		}

		Command next = commands.peek();
		if (next == null) {
			return;
		}
		if (next.type == CommandType.SET_ROOT) {
			if (!reactManager.isReactModuleRegisterCompleted() || activity.getSupportFragmentManager().isStateSaved()) {
				return;
			}
		}

		Command command = commands.poll();
		if (command == null) {
			return;
		}

		executingCommand = true;
		activeCommand = command;
		final int generation = commandGeneration;
		final AtomicBoolean completed = new AtomicBoolean(false);

		final Navigator.Callback finishCommand = result -> {
			if (!completed.compareAndSet(false, true)) {
				return;
			}
			if (activeTimeoutRunnable != null) {
				mainHandler.removeCallbacks(activeTimeoutRunnable);
				activeTimeoutRunnable = null;
			}
			Navigator.Callback cb = command.callback;
			command.callback = null;
			if (activeCommand == command) {
				activeCommand = null;
			}
			if (generation != commandGeneration) {
				return;
			}
			if (cb != null) {
				cb.invoke(result);
			}
			executingCommand = false;
			mainHandler.post(this::drain);
		};

		Runnable timeoutRunnable = () -> {
			if (!completed.get() && generation == commandGeneration) {
				FLog.w(TAG, "Navigation command timed out, unlocking command queue. action=" + (command.action != null ? command.action : "setRoot"));
				if (command.type == CommandType.SET_ROOT) {
					rootGeneration++;
				}
				if (pendingInstallSetRootCallback == finishCommand) {
					pendingInstallSetRootCallback = null;
				}
				if (activeSetRootCallback == finishCommand) {
					activeSetRootCallback = null;
				}
				finishCommand.invoke(DispatchResult.fail(DispatchResult.CODE_NOT_READY, "Navigation command timed out."));
			}
		};
		activeTimeoutRunnable = timeoutRunnable;
		mainHandler.postDelayed(timeoutRunnable, COMMAND_TIMEOUT_MS);

		if (command.type == CommandType.SET_ROOT) {
			executeSetRoot(activity, command, finishCommand);
		} else {
			executeDispatch(activity, command, generation, completed, finishCommand);
		}
	}

	private void executeSetRoot(
		@NonNull ReactAppCompatActivity activity,
		@NonNull Command command,
		@NonNull Navigator.Callback finishCommand
	) {
		ReactContext reactContext = reactManager.getCurrentReactContext();
		if (reactContext == null || !reactContext.hasActiveReactInstance()) {
			FLog.w(TAG, "ReactContext hasn't active ReactInstance, skip action `setRoot`.");
			finishCommand.invoke(DispatchResult.fail(DispatchResult.CODE_NOT_READY, "ReactContext has no active ReactInstance."));
			return;
		}

		AwesomeFragment fragment;
		try {
			fragment = reactManager.createFragment(command.layout);
		} catch (RuntimeException e) {
			FLog.e(TAG, "Failed to create root fragment", e);
			finishCommand.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, e.getMessage()));
			return;
		}
		if (fragment == null) {
			finishCommand.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Unable to create root fragment."));
			return;
		}

		if (command.layout != null) {
			reactManager.recordRootLayout(command.layout, command.sticky);
		}
		pendingInstallSetRootCallback = finishCommand;
		FLog.i(TAG, "Have active Activity and React module was registered, set root Fragment immediately.");
		activity.setActivityRootFragment(fragment);
	}

	private void executeDispatch(
		@NonNull ReactAppCompatActivity activity,
		@NonNull Command command,
		int generation,
		@NonNull AtomicBoolean completed,
		@NonNull Navigator.Callback finishCommand
	) {
		activity.scheduleTaskAtStarted(() -> {
			if (completed.get() || generation != commandGeneration) {
				return;
			}
			if (activity.isFinishingOrDestroyed()) {
				finishCommand.invoke(DispatchResult.fail(DispatchResult.CODE_HOST_UNAVAILABLE, "Navigation host is unavailable."));
				return;
			}
			if (!isViewHierarchyReady()) {
				finishCommand.invoke(DispatchResult.fail(DispatchResult.CODE_NOT_READY, "View hierarchy is not ready."));
				return;
			}

			String sceneId = command.sceneId;
			String action = command.action;
			ReadableMap extras = command.extras;
			if (sceneId == null || action == null || extras == null) {
				finishCommand.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Invalid navigation command."));
				return;
			}

			AwesomeFragment target = FragmentHelper.findAwesomeFragment(activity.getSupportFragmentManager(), sceneId);
			if (target == null) {
				FLog.w(TAG, "Can't find target scene for action:" + action + ", maybe the scene is gone.\nparams: " + extras);
				finishCommand.invoke(DispatchResult.fail(DispatchResult.CODE_SCENE_NOT_FOUND, "Can't find target scene for action: " + action));
				return;
			}

			if (!target.isAdded() || FragmentHelper.isRemoving(target)) {
				finishCommand.invoke(DispatchResult.fail(DispatchResult.CODE_SCENE_NOT_FOUND, "Target scene is detached or being removed."));
				return;
			}

			reactManager.handleNavigation(target, action, extras, finishCommand);
		}, () -> {
			if (!completed.get() && generation == commandGeneration) {
				finishCommand.invoke(DispatchResult.fail(DispatchResult.CODE_HOST_UNAVAILABLE, "Navigation host was destroyed."));
			}
		});
	}

	void installRootFragment(
		@NonNull ReactAppCompatActivity activity,
		@NonNull Runnable installAction
	) {
		long generation = ++rootGeneration;
		boolean directNativeInstall = pendingInstallSetRootCallback == null;
		Navigator.Callback previousCallback = activeSetRootCallback;
		activeSetRootCallback = pendingInstallSetRootCallback;
		pendingInstallSetRootCallback = null;
		if (previousCallback != null && previousCallback != activeSetRootCallback) {
			previousCallback.invoke(DispatchResult.fail(DispatchResult.CODE_SUPERSEDED, "setRoot was superseded by a newer call."));
		}
		if (directNativeInstall) {
			supersedeQueuedCommands(true, "Navigation command was superseded by a root replacement.");
		}

		setViewHierarchyReady(false);
		NativeEvent willEvent = NativeEvent.getInstance();
		if (willEvent != null) {
			willEvent.emitWillSetRoot();
		}

		installAction.run();

		final Navigator.Callback capturedCallback = activeSetRootCallback;
		activity.scheduleTaskAtStarted(() -> {
			if (generation != rootGeneration || activity.isFinishingOrDestroyed()) {
				return;
			}
			FragmentManager fragmentManager = activity.getSupportFragmentManager();
			if (!fragmentManager.isStateSaved()) {
				fragmentManager.executePendingTransactions();
			}
			activity.updateBackPressedCallbackState();
			setViewHierarchyReady(true);
			if (activeSetRootCallback == capturedCallback) {
				activeSetRootCallback = null;
			}
			if (capturedCallback != null) {
				capturedCallback.invoke(DispatchResult.ok());
			}
			NativeEvent didEvent = NativeEvent.getInstance();
			if (didEvent != null) {
				didEvent.emitDidSetRoot();
			}
		}, () -> {
			if (activeSetRootCallback == capturedCallback) {
				activeSetRootCallback = null;
			}
			if (capturedCallback != null) {
				capturedCallback.invoke(DispatchResult.fail(DispatchResult.CODE_HOST_UNAVAILABLE, "Navigation host was destroyed."));
			}
		});
	}

	void invalidate(@NonNull String reason) {
		commandGeneration++;
		rootGeneration++;
		if (activeTimeoutRunnable != null) {
			mainHandler.removeCallbacks(activeTimeoutRunnable);
			activeTimeoutRunnable = null;
		}
		executingCommand = false;

		Command running = activeCommand;
		activeCommand = null;
		List<Command> pendingCommands = new ArrayList<>(commands);
		commands.clear();

		Navigator.Callback pendingInstall = pendingInstallSetRootCallback;
		pendingInstallSetRootCallback = null;
		Navigator.Callback activeSetRoot = activeSetRootCallback;
		activeSetRootCallback = null;

		List<ReadyTask> cancelledReadyTasks = new ArrayList<>(readyTasks);
		readyTasks.clear();
		viewHierarchyReady = false;

		DispatchResult unavailable = DispatchResult.fail(DispatchResult.CODE_HOST_UNAVAILABLE, reason);
		if (running != null && running.callback != null) {
			Navigator.Callback cb = running.callback;
			running.callback = null;
			cb.invoke(unavailable);
		}
		if (pendingInstall != null) {
			pendingInstall.invoke(unavailable);
		}
		if (activeSetRoot != null && activeSetRoot != pendingInstall) {
			activeSetRoot.invoke(unavailable);
		}
		for (Command command : pendingCommands) {
			if (command.callback != null) {
				Navigator.Callback cb = command.callback;
				command.callback = null;
				cb.invoke(unavailable);
			}
		}
		for (ReadyTask task : cancelledReadyTasks) {
			task.onCancelled();
		}
	}

	private void supersedeQueuedCommands(boolean dispatchOnly, @NonNull String message) {
		if (commands.isEmpty()) {
			return;
		}
		List<Navigator.Callback> supersededCallbacks = new ArrayList<>();
		Iterator<Command> iterator = commands.iterator();
		while (iterator.hasNext()) {
			Command queued = iterator.next();
			if (!dispatchOnly || queued.type == CommandType.DISPATCH) {
				if (queued.callback != null) {
					supersededCallbacks.add(queued.callback);
					queued.callback = null;
				}
				iterator.remove();
			}
		}
		for (Navigator.Callback superseded : supersededCallbacks) {
			superseded.invoke(DispatchResult.fail(DispatchResult.CODE_SUPERSEDED, message));
		}
	}
}
