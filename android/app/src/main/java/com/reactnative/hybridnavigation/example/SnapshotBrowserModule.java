package com.reactnative.hybridnavigation.example;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import com.facebook.react.bridge.Promise;
import com.facebook.react.bridge.ReactApplicationContext;
import com.facebook.react.bridge.ReactContextBaseJavaModule;
import com.facebook.react.bridge.ReactMethod;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicLong;

public class SnapshotBrowserModule extends ReactContextBaseJavaModule {
	private static final long SERVER_LIFETIME_MS = 30_000L;
	private static final String CHROME_PACKAGE = "com.android.chrome";

	private final Object lock = new Object();
	private final AtomicLong generation = new AtomicLong(0);
	private final Handler mainHandler = new Handler(Looper.getMainLooper());
	private ServerSocket activeServer;

	public SnapshotBrowserModule(@NonNull ReactApplicationContext reactContext) {
		super(reactContext);
	}

	@NonNull
	@Override
	public String getName() {
		return "SnapshotBrowser";
	}

	@Override
	public void invalidate() {
		super.invalidate();
		stopActiveServer();
	}

	private void stopActiveServer() {
		synchronized (lock) {
			if (activeServer != null) {
				try {
					activeServer.close();
				} catch (IOException ignored) {
				}
				activeServer = null;
			}
		}
	}

	@ReactMethod
	public void openHtml(@NonNull String html, @NonNull Promise promise) {
		final byte[] htmlBytes = html.getBytes(StandardCharsets.UTF_8);
		final long currentGen = generation.incrementAndGet();

		stopActiveServer();

		final ServerSocket server;
		try {
			server = new ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"));
		} catch (IOException e) {
			promise.reject("BIND_ERROR", "Unable to start local preview server.", e);
			return;
		}

		synchronized (lock) {
			activeServer = server;
		}

		final int port = server.getLocalPort();
		final String url = "http://127.0.0.1:" + port + "/";

		Thread worker = new Thread(() -> {
			while (!server.isClosed()) {
				try (Socket client = server.accept()) {
					client.setSoTimeout(2000);
					BufferedReader reader = new BufferedReader(
						new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8)
					);
					String requestLine = reader.readLine();
					OutputStream out = client.getOutputStream();
					if (requestLine != null && requestLine.startsWith("GET /favicon.ico")) {
						out.write("HTTP/1.1 204 No Content\r\nConnection: close\r\n\r\n"
							.getBytes(StandardCharsets.US_ASCII));
					} else {
						String headers = "HTTP/1.1 200 OK\r\n"
							+ "Content-Type: text/html; charset=utf-8\r\n"
							+ "Content-Length: " + htmlBytes.length + "\r\n"
							+ "Cache-Control: no-store\r\n"
							+ "Connection: close\r\n\r\n";
						out.write(headers.getBytes(StandardCharsets.US_ASCII));
						out.write(htmlBytes);
					}
					out.flush();
				} catch (IOException ignored) {
					if (server.isClosed()) {
						break;
					}
				}
			}
		}, "SnapshotBrowserServer-" + currentGen);
		worker.setDaemon(true);
		worker.start();

		mainHandler.postDelayed(() -> {
			if (generation.get() == currentGen) {
				stopActiveServer();
			}
		}, SERVER_LIFETIME_MS);

		mainHandler.post(() -> {
			ReactApplicationContext context = getReactApplicationContext();
			Uri uri = Uri.parse(url);
			Intent chromeIntent = new Intent(Intent.ACTION_VIEW, uri);
			chromeIntent.setPackage(CHROME_PACKAGE);
			chromeIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
			try {
				context.startActivity(chromeIntent);
				promise.resolve(url);
				return;
			} catch (ActivityNotFoundException ignored) {
				// Fall back to default browser if Chrome is not installed.
			} catch (Exception e) {
				stopActiveServer();
				promise.reject("OPEN_FAILED", "Unable to open Chrome browser.", e);
				return;
			}

			Intent fallbackIntent = new Intent(Intent.ACTION_VIEW, uri);
			fallbackIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
			try {
				context.startActivity(fallbackIntent);
				promise.resolve(url);
			} catch (Exception e) {
				stopActiveServer();
				promise.reject("OPEN_FAILED", "No browser app available to open snapshot.", e);
			}
		});
	}
}
