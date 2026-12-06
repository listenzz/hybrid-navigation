package com.navigation.androidx;

import android.os.Handler;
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
        boolean cancelled;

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
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private boolean mExecutePosted;
    private final Runnable mExecuteRunnable = () -> {
        mExecutePosted = false;
        considerExecute();
    };

    @NonNull
    public Runnable scheduleTaskAtStarted(Runnable runnable) {
        return scheduleTaskAtStarted(runnable, null);
    }

    @NonNull
    public Runnable scheduleTaskAtStarted(@NonNull Runnable runnable, @Nullable Runnable onCancelled) {
        assertMainThread();
        if (getLifecycle().getCurrentState() == Lifecycle.State.DESTROYED) {
            if (onCancelled != null) {
                onCancelled.run();
            }
            return () -> {};
        }
        ScheduledTask scheduled = new ScheduledTask(runnable, onCancelled);
        mTasks.add(scheduled);
        if (!mExecutePosted) {
            considerExecute();
        }
        return () -> {
            scheduled.cancelled = true;
            mTasks.remove(scheduled);
        };
    }

    private boolean mExecuting;

    @Override
    public void onStateChanged(@NonNull LifecycleOwner source, @NonNull Lifecycle.Event event) {
        if (getLifecycle().getCurrentState() == Lifecycle.State.DESTROYED) {
            mHandler.removeCallbacks(mExecuteRunnable);
            mExecutePosted = false;
            List<ScheduledTask> cancelled = new ArrayList<>(mTasks);
            mTasks.clear();
            getLifecycle().removeObserver(this);
            for (ScheduledTask scheduledTask : cancelled) {
                if (!scheduledTask.cancelled && scheduledTask.onCancelled != null) {
                    scheduledTask.onCancelled.run();
                }
            }
            return;
        }
        if (isAtLeastStarted() && !mTasks.isEmpty() && !mExecutePosted) {
            mExecutePosted = true;
            mHandler.post(mExecuteRunnable);
        }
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
                if (!scheduledTask.cancelled) {
                    scheduledTask.task.run();
                }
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
