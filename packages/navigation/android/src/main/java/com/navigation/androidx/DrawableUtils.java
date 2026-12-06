package com.navigation.androidx;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.LruCache;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class DrawableUtils {

    private static final String TAG = "Navigation";
    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 10_000;

    public interface Callback {
        void onLoaded(@Nullable Drawable drawable);
    }

    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2, runnable -> {
        Thread thread = new Thread(runnable, "HybridNavigationDrawableLoader");
        thread.setDaemon(true);
        return thread;
    });
    private static final LruCache<String, Bitmap> MEMORY_CACHE = new LruCache<>(4 * 1024 * 1024) {
        @Override
        protected int sizeOf(@NonNull String key, @NonNull Bitmap value) {
            return value.getAllocationByteCount();
        }
    };

    public static boolean isRemoteUri(@Nullable String uri) {
        return uri != null && (uri.startsWith("http://") || uri.startsWith("https://"));
    }

    @Nullable
    public static Drawable fromUri(@NonNull Context context, @NonNull String uri) {
        if (isRemoteUri(uri)) {
            Bitmap cached = MEMORY_CACHE.get(uri);
            return cached != null ? new BitmapDrawable(context.getResources(), cached) : null;
        } else if (uri.startsWith("file://")) {
            Bitmap bitmap = BitmapFactory.decodeFile(Uri.parse(uri).getPath());
            return bitmap != null ? new BitmapDrawable(context.getResources(), bitmap) : null;
        } else {
            int resId = fromResourceDrawableId(context, uri);
            return resId > 0 ? ContextCompat.getDrawable(context, resId) : null;
        }
    }

    public static void loadFromUri(@NonNull Context context, @NonNull String uri, @NonNull Callback callback) {
        if (!isRemoteUri(uri)) {
            callback.onLoaded(fromUri(context, uri));
            return;
        }

        Bitmap cached = MEMORY_CACHE.get(uri);
        if (cached != null) {
            callback.onLoaded(new BitmapDrawable(context.getResources(), cached));
            return;
        }

        Context appContext = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            Bitmap bitmap = fetchBitmap(uri);
            if (bitmap != null) {
                MEMORY_CACHE.put(uri, bitmap);
            }
            MAIN_HANDLER.post(() -> {
                Drawable drawable = bitmap != null ? new BitmapDrawable(appContext.getResources(), bitmap) : null;
                callback.onLoaded(drawable);
            });
        });
    }

    @Nullable
    private static Bitmap fetchBitmap(@NonNull String uri) {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(uri);
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setDoInput(true);
            connection.connect();
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) {
                return null;
            }
            try (InputStream stream = connection.getInputStream()) {
                return BitmapFactory.decodeStream(stream);
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to load drawable from " + uri + ": " + e);
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    public static int fromResourceDrawableId(@NonNull Context context, @Nullable String name) {
        if (name == null || name.isEmpty()) {
            return 0;
        }
        return context.getResources().getIdentifier(
                name,
                "drawable",
                context.getPackageName());
    }
}
