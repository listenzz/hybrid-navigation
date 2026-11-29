package com.reactnative.hybridnavigation;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.facebook.common.logging.FLog;
import com.facebook.react.ReactHost;
import com.facebook.react.bridge.Arguments;
import com.facebook.react.interfaces.fabric.ReactSurface;

public class ReactFragment extends HybridFragment implements ReactManager.ReactBridgeReloadListener {

	protected static final String TAG = "Navigation";

	private HBDRootView reactRootView;

	private ReactSurface reactSurface;

	@Nullable
	private ReactManager.ReactModuleRegisterListener pendingRegisterListener;

	@Override
	protected boolean isNativeManagedLifecycle() {
		return false;
	}

	@Nullable
	@Override
	public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
		View view = inflater.inflate(R.layout.nav_fragment_react, container, false);
		reactRootView = view.findViewById(R.id.react_content);
		if (isReactModuleRegisterCompleted()) {
			mountReactView();
		} else {
			scheduleMountWhenRegistered();
		}
		return view;
	}

	private void scheduleMountWhenRegistered() {
		clearPendingRegisterListener();
		pendingRegisterListener = new ReactManager.ReactModuleRegisterListener() {
			@Override
			public void onReactModuleRegisterCompleted() {
				clearPendingRegisterListener();
				if (reactRootView == null || reactSurface != null || !isAdded()) {
					return;
				}
				mountReactView();
				if (isResumed() && !isResumingForRedirect()) {
					getLifecycleStateMachine().onHostResume(canEmitReactVisibility());
				}
			}
		};
		getReactManager().addReactModuleRegisterListener(pendingRegisterListener);
	}

	private void clearPendingRegisterListener() {
		if (pendingRegisterListener != null) {
			getReactManager().removeReactModuleRegisterListener(pendingRegisterListener);
			pendingRegisterListener = null;
		}
	}

	@Override
	public void onDestroyView() {
		super.onDestroyView();
		clearPendingRegisterListener();
		unmountReactView();
		reactRootView = null;
	}

	@Override
	public void onResume() {
		super.onResume();
		if (isResumingForRedirect()) {
			return;
		}
		getLifecycleStateMachine().onHostResume(canEmitReactVisibility());
	}

	@Override
	public void onPause() {
		super.onPause();
		getLifecycleStateMachine().onHostPause(canEmitReactVisibility());
	}

	private boolean canEmitReactVisibility() {
		return reactSurface != null && isReactModuleRegisterCompleted() && isReactContextResumed();
	}

	@Override
	public void onReload() {
		getLifecycleStateMachine().onReload();
		unmountReactView();
	}

	private void mountReactView() {
		initReactRootView();
		getReactManager().addReactBridgeReloadListener(this);
		getLifecycleStateMachine().onMount();
	}

	private void unmountReactView() {
		getReactManager().removeReactBridgeReloadListener(this);
		getLifecycleStateMachine().onUnmount();

		if (reactSurface != null) {
			FLog.w(TAG, "销毁页面-：" + getModuleName());
			reactSurface = null;
		}

		if (reactRootView != null) {
			reactRootView.clearSurface(true);
		}

	}

	@Override
	protected boolean onBackPressed() {
		return super.onBackPressed();
	}

	public void signalFirstRenderComplete() {
		boolean canEmit = canEmitReactVisibility() && isResumed() && !isResumingForRedirect();
		getLifecycleStateMachine().onFirstRenderComplete(canEmit);
	}

	public boolean isFirstRenderCompleted() {
		return getLifecycleStateMachine().isFirstRendered();
	}

	@Override
	public void onFragmentResult(int requestCode, int resultCode, Bundle data) {
		super.onFragmentResult(requestCode, resultCode, data);
		Bundle result = new Bundle();
		result.putInt("requestCode", requestCode);
		result.putInt("resultCode", resultCode);
		result.putBundle("resultData", data);
		result.putString("sceneId", getSceneId());
		NativeEvent nativeEvent = NativeEvent.getInstance();
		if (nativeEvent != null) {
			nativeEvent.emitOnResult(Arguments.fromBundle(result));
		}
	}

	private void initReactRootView() {
		ReactHost reactHost = getReactManager().getReactHost();
		ReactSurface reactSurface = reactHost.createSurface(requireContext(), getModuleName(), getProps());
		this.reactSurface = reactSurface;

		HBDRootView rootView = reactRootView;
		if (rootView == null) {
			throw new IllegalStateException("[Navigation] HBDRootView 还没有创建。");
		}
		rootView.setAppProperties(getProps());
		rootView.setSurface(reactSurface);
	}

	@Override
	public void setAppProperties(@NonNull Bundle props) {
		super.setAppProperties(props);
		if (isReactModuleRegisterCompleted() && reactRootView != null) {
			reactRootView.setAppProperties(getProps());
		}
	}

	@Override
	public String getDebugTag() {
		return "[" + getModuleName() + "]";
	}

}
