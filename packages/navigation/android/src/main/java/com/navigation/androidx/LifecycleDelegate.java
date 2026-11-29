package com.navigation.androidx;

import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.UiThread;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleEventObserver;
import androidx.lifecycle.LifecycleOwner;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;

@UiThread
public class LifecycleDelegate implements LifecycleEventObserver {

    private static final class ScheduledTask {
        final Runnable task;
        @Nullable
        final Runnable onCancelled;

        ScheduledTask(@NonNull Runnable task, @Nullable Runnable onCancelled) {
            this.task = task;
            this.onCancelled = onCancelled;
        }
    }

    public LifecycleDelegate(LifecycleOwner lifecycleOwner) {
        mLifecycleOwner = lifecycleOwner;
        lifecycleOwner.getLifecycle().addObserver(this);
    }

    private static final String TAG = "Navigation";

    private final Queue<ScheduledTask> mTasks = new LinkedList<>();

    private final LifecycleOwner mLifecycleOwner;

    public void scheduleTaskAtStarted(Runnable runnable) {
        scheduleTaskAtStarted(runnable, null);
    }

    public void scheduleTaskAtStarted(@NonNull Runnable runnable, @Nullable Runnable onCancelled) {
        assertMainThread();
        if (getLifecycle().getCurrentState() == Lifecycle.State.DESTROYED) {
            if (onCancelled != null) {
                onCancelled.run();
            }
            return;
        }
        mTasks.add(new ScheduledTask(runnable, onCancelled));
        considerExecute();
    }

    private boolean mExecuting;

    @Override
    public void onStateChanged(@NonNull LifecycleOwner source, @NonNull Lifecycle.Event event) {
        if (getLifecycle().getCurrentState() == Lifecycle.State.DESTROYED) {
            List<ScheduledTask> cancelled = new ArrayList<>(mTasks);
            mTasks.clear();
            getLifecycle().removeObserver(this);
            for (ScheduledTask scheduledTask : cancelled) {
                if (scheduledTask.onCancelled != null) {
                    scheduledTask.onCancelled.run();
                }
            }
            return;
        }
        considerExecute();
    }

    void considerExecute() {
        if (!isAtLeastStarted()) {
            return;
        }

        if (mExecuting) {
            return;
        }

        mExecuting = true;
        try {
            ScheduledTask scheduledTask = mTasks.poll();
            while (scheduledTask != null) {
                scheduledTask.task.run();
                if (!isAtLeastStarted()) {
                    break;
                }
                scheduledTask = mTasks.poll();
            }
        } finally {
            mExecuting = false;
        }
    }

    boolean isAtLeastStarted() {
        return getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.STARTED);
    }

    private Lifecycle getLifecycle() {
        return mLifecycleOwner.getLifecycle();
    }

    private void assertMainThread() {
        if (!isMainThread()) {
            throw new IllegalStateException("you should perform the task at main thread.");
        }
    }

    static boolean isMainThread() {
        return Looper.getMainLooper().getThread() == Thread.currentThread();
    }

}
