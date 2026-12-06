package com.reactnative.hybridnavigation;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.facebook.react.interfaces.TaskInterface;
import com.facebook.react.interfaces.fabric.ReactSurface;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

final class ReactSurfaceCleanup {

	private static final long CLEANUP_TIMEOUT_MS = 5000L;
	private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
	private static final AtomicInteger THREAD_COUNTER = new AtomicInteger(0);
	private static final ExecutorService EXECUTOR = createExecutor();

	private static ExecutorService createExecutor() {
		ThreadPoolExecutor executor = new ThreadPoolExecutor(
			4,
			4,
			30L,
			TimeUnit.SECONDS,
			new LinkedBlockingQueue<>(),
			runnable -> {
				Thread thread = new Thread(runnable, "ReactSurfaceCleanup-" + THREAD_COUNTER.incrementAndGet());
				thread.setDaemon(true);
				return thread;
			}
		);
		executor.allowCoreThreadTimeOut(true);
		return executor;
	}

	private ReactSurfaceCleanup() {
	}

	static void stopThenRun(
		@NonNull ReactSurface surface,
		@Nullable TaskInterface<Void> startTask,
		@Nullable Runnable completion
	) {
		stopThenRun(surface, startTask, false, completion);
	}

	static void stopThenRun(
		@NonNull ReactSurface surface,
		@Nullable TaskInterface<Void> startTask,
		boolean detachImmediately,
		@Nullable Runnable completion
	) {
		if (detachImmediately || startTask == null || startTask.isCompleted()) {
			TaskInterface<Void> stopTask = null;
			try {
				stopTask = surface.stop();
			} catch (RuntimeException ignored) {
			}
			final TaskInterface<Void> pendingStopTask = stopTask;
			EXECUTOR.execute(() -> {
				waitForTask(pendingStopTask);
				if (completion != null) {
					MAIN_HANDLER.post(completion);
				}
			});
			return;
		}
		EXECUTOR.execute(() -> {
			// RN 0.84/0.85 can ignore stopSurface if it runs before startSurface marks the surface running.
			waitForTask(startTask);
			try {
				waitForTask(surface.stop());
			} catch (RuntimeException ignored) {
			}
			if (completion != null) {
				MAIN_HANDLER.post(completion);
			}
		});
	}

	private static void waitForTask(@Nullable TaskInterface<Void> task) {
		if (task == null) {
			return;
		}

		try {
			task.waitForCompletion(CLEANUP_TIMEOUT_MS, TimeUnit.MILLISECONDS);
		} catch (InterruptedException ignored) {
			Thread.currentThread().interrupt();
		}
	}
}
