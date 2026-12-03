package com.reactnative.hybridnavigation.navigator;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.facebook.react.bridge.Arguments;
import com.facebook.react.bridge.ReadableMap;
import com.navigation.androidx.AwesomeFragment;
import com.navigation.androidx.FragmentHelper;
import com.navigation.androidx.PresentableActivity;
import com.navigation.androidx.PresentationStyle;
import com.navigation.androidx.StackFragment;
import com.navigation.androidx.TransitionAnimation;
import com.reactnative.hybridnavigation.DispatchResult;
import com.reactnative.hybridnavigation.HybridFragment;
import com.reactnative.hybridnavigation.Navigator;
import com.reactnative.hybridnavigation.ReactManager;
import com.reactnative.hybridnavigation.ReactStackFragment;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

public class ScreenNavigator implements Navigator {

    final static String TAG = "Navigation";

    private final List<String> supportActions = Arrays.asList("present", "presentLayout", "dismiss", "showModal", "showModalLayout", "hideModal", "close");

    @Override
    @NonNull
    public String name() {
        return "screen";
    }

    @Override
    @NonNull
    public List<String> supportActions() {
        return supportActions;
    }

    @Override
    @Nullable
    public AwesomeFragment createFragment(@NonNull ReadableMap layout) {
        if (!layout.hasKey(name())) {
            return null;
        }

        ReadableMap screen = layout.getMap(name());
        if (screen == null) {
            throw new IllegalArgumentException("screen should be an object.");
        }

        String moduleName = screen.getString("moduleName");
        if (moduleName == null) {
            throw new IllegalArgumentException("moduleName is required.");
        }

        Bundle props = buildProps(screen);
        Bundle options = buildOptions(screen);

        return getReactManager().createFragment(moduleName, props, options);
    }

    @Override
    public Bundle buildRouteGraph(@NonNull AwesomeFragment fragment) {
        if (!(fragment instanceof HybridFragment hybridFragment) || !fragment.isAdded()) {
            return null;
        }

		Bundle route = new Bundle();
        route.putString("layout", name());
        route.putString("sceneId", hybridFragment.getSceneId());
        route.putString("moduleName", hybridFragment.getModuleName());
        route.putString("mode", Navigator.Util.getMode(fragment));
        return route;
    }

    @Override
    public HybridFragment primaryFragment(@NonNull AwesomeFragment fragment) {
        if (!(fragment instanceof HybridFragment) || !fragment.isAdded()) {
            return null;
        }

        AwesomeFragment presented = FragmentHelper.getFragmentAfter(fragment);
		return (HybridFragment) Objects.requireNonNullElse(presented, fragment);
	}

    @Override
    public void handleNavigation(@NonNull AwesomeFragment target, @NonNull String action, @NonNull ReadableMap extras, @NonNull Callback callback) {
        switch (action) {
            case "present":
                handlePresent(target, extras, callback);
                break;
            case "close":
                handleClose(target, extras, callback);
                break;
            case "dismiss":
                handleDismissInternal(target, extras, callback);
                break;
            case "showModal":
                handleShowModal(target, extras, callback);
                break;
            case "hideModal":
                handleDismissInternal(target, extras, callback);
                break;
            case "presentLayout":
                handlePresentLayout(target, extras, callback);
                break;
            case "showModalLayout":
                handleShowModalLayout(target, extras, callback);
                break;
            default:
                callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Unsupported screen action: " + action));
                break;
        }
    }

    @Nullable
    private String resolvedSceneId(@NonNull AwesomeFragment fragment) {
        HybridFragment primary = getReactManager().primaryFragment(fragment);
        if (primary != null) {
            return primary.getSceneId();
        }
        return fragment.getSceneId();
    }

    private void handleShowModalLayout(@NonNull AwesomeFragment presenting, @NonNull ReadableMap extras, @NonNull Callback callback) {
        AwesomeFragment presented = presenting.getPresentedFragment();
        if (presented != null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_ALREADY_PRESENTING, "Target scene is already presenting another scene."));
            return;
        }

        ReadableMap layout = extras.hasKey("layout") ? extras.getMap("layout") : null;
        presented = getReactManager().createFragment(layout);
        if (presented == null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Unable to create modal layout."));
            return;
        }
        Bundle args = FragmentHelper.getArguments(presented);
        args.putString(PresentableActivity.ARG_PRESENTING_SCENE_ID, presenting.getSceneId());
        presented.setArguments(args);
        presented.setPresentationStyle(PresentationStyle.OverFullScreen);
        int requestCode = getRequestCode(extras);
        AwesomeFragment finalPresented = presented;
        presenting.presentFragment(presented, requestCode, () -> callback.invoke(DispatchResult.ok(resolvedSceneId(finalPresented))), TransitionAnimation.None);
    }

    private boolean isInsideModal(@NonNull AwesomeFragment fragment) {
        AwesomeFragment current = fragment;
        while (current != null) {
            if (current.getPresentationStyle() == PresentationStyle.OverFullScreen) {
                return true;
            }
            current = current.getParentAwesomeFragment();
        }
        return false;
    }

    private void handlePresentLayout(@NonNull AwesomeFragment presenting, @NonNull ReadableMap extras, @NonNull Callback callback) {
        if (isInsideModal(presenting)) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Cannot present a scene on top of a modal."));
            return;
        }
        AwesomeFragment presented = presenting.getPresentedFragment();
        if (presented != null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_ALREADY_PRESENTING, "Target scene is already presenting another scene."));
            return;
        }

        ReadableMap layout = extras.hasKey("layout") ? extras.getMap("layout") : null;
        presented = getReactManager().createFragment(layout);
        if (presented == null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Unable to create presented layout."));
            return;
        }
        int requestCode = getRequestCode(extras);
        AwesomeFragment finalPresented = presented;
        presenting.presentFragment(presented, requestCode, () -> callback.invoke(DispatchResult.ok(resolvedSceneId(finalPresented))));
    }

    private void handleShowModal(@NonNull AwesomeFragment presenting, @NonNull ReadableMap extras, @NonNull Callback callback) {
        AwesomeFragment presented = presenting.getPresentedFragment();
        if (presented != null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_ALREADY_PRESENTING, "Target scene is already presenting another scene."));
            return;
        }

        presented = createFragmentWithExtras(extras);
        if (presented == null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Unable to create modal screen."));
            return;
        }

        Bundle args = FragmentHelper.getArguments(presented);
        args.putString(PresentableActivity.ARG_PRESENTING_SCENE_ID, presenting.getSceneId());
        presented.setArguments(args);
        presented.setPresentationStyle(PresentationStyle.OverFullScreen);

        int requestCode = getRequestCode(extras);
        AwesomeFragment finalPresented = presented;
        presenting.presentFragment(presented, requestCode, () -> callback.invoke(DispatchResult.ok(finalPresented.getSceneId())), TransitionAnimation.None);
    }

    private void applyPendingResultIfPresent(@NonNull AwesomeFragment target, @NonNull ReadableMap extras) {
        if (!extras.hasKey("result") || extras.isNull("result")) {
            return;
        }
        ReadableMap pendingResult = extras.getMap("result");
        if (pendingResult == null || !pendingResult.hasKey("code") || pendingResult.isNull("code")) {
            return;
        }
        int resultCode = pendingResult.getInt("code");
        Bundle resultData = null;
        if (pendingResult.hasKey("data") && !pendingResult.isNull("data")) {
            ReadableMap dataMap = pendingResult.getMap("data");
            if (dataMap != null) {
                resultData = Arguments.toBundle(dataMap);
            }
        }
        target.setLocalResult(resultCode, resultData);
    }

    private void handleClose(@NonNull AwesomeFragment target, @NonNull ReadableMap extras, @NonNull Callback callback) {
        AwesomeFragment host = target;
        while (host.getParentAwesomeFragment() != null && !host.definesPresentationContext()) {
            host = host.getParentAwesomeFragment();
        }
        if (host.getPresentedFragment() != null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_COVERED, "Target scene is covered by a presented scene."));
            return;
        }

        StackFragment popStack = null;
        for (AwesomeFragment child = target; child != host; child = child.getParentAwesomeFragment()) {
            if (child.getParentAwesomeFragment() instanceof StackFragment stack) {
                if (stack.getTopFragment() != child) {
                    callback.invoke(DispatchResult.fail(DispatchResult.CODE_COVERED, "Target scene is covered in its stack."));
                    return;
                }
                if (popStack == null && stack.getRootFragment() != child) {
                    popStack = stack;
                }
            }
        }
        if (popStack != null) {
            AwesomeFragment top = popStack.getTopFragment();
            popStack.popFragment(() -> {
                applyPendingResultIfPresent(top, extras);
                callback.invoke(DispatchResult.ok());
            });
            return;
        }
        if (host.getPresentingFragment() == null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Target scene cannot be closed."));
            return;
        }
        AwesomeFragment dismissed = host;
        TransitionAnimation animation = isInsideModal(target) ? TransitionAnimation.None : TransitionAnimation.Present;
        dismissed.dismissFragment(() -> {
            applyPendingResultIfPresent(dismissed, extras);
            callback.invoke(DispatchResult.ok());
        }, animation);
    }

    private void handleDismissInternal(@NonNull AwesomeFragment presented, @NonNull ReadableMap extras, @NonNull Callback callback) {
        if (extras.hasKey("target") && "self".equals(extras.getString("target")) && presented.getPresentedFragment() != null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_COVERED, "Target scene is covered by a presented scene."));
            return;
        }
        if (presented.getPresentingFragment() == null && presented.getPresentedFragment() == null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Nothing to dismiss."));
            return;
        }
        TransitionAnimation animation = isInsideModal(presented) ? TransitionAnimation.None : TransitionAnimation.Present;
        presented.dismissFragment(() -> callback.invoke(DispatchResult.ok()), animation);
    }

    private void handlePresent(@NonNull AwesomeFragment presenting, @NonNull ReadableMap extras, @NonNull Callback callback) {
        if (isInsideModal(presenting)) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Cannot present a scene on top of a modal."));
            return;
        }
        AwesomeFragment presented = presenting.getPresentedFragment();
        if (presented != null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_ALREADY_PRESENTING, "Target scene is already presenting another scene."));
            return;
        }

        presented = createFragmentWithExtras(extras);
        if (presented == null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Unable to create presented screen."));
            return;
        }

        Bundle args = FragmentHelper.getArguments(presented);
        args.putString(PresentableActivity.ARG_PRESENTING_SCENE_ID, presenting.getSceneId());
        presented.setArguments(args);

        int requestCode = getRequestCode(extras);
        ReactStackFragment stackFragment = new ReactStackFragment();
        stackFragment.setRootFragment(presented);
        AwesomeFragment finalPresented = presented;
        presenting.presentFragment(stackFragment, requestCode, () -> callback.invoke(DispatchResult.ok(finalPresented.getSceneId())));
    }

    private int getRequestCode(@NonNull ReadableMap extras) {
        if (extras.hasKey("requestCode") && !extras.isNull("requestCode")) {
            return extras.getInt("requestCode");
        }
        return 0;
    }

    private AwesomeFragment createFragmentWithExtras(@NonNull ReadableMap extras) {
        if (!extras.hasKey("moduleName")) {
            return null;
        }

        String moduleName = extras.getString("moduleName");
        if (moduleName == null) {
            return null;
        }

        Bundle props = buildProps(extras);
        Bundle options = buildOptions(extras);
        return getReactManager().createFragment(moduleName, props, options);
    }

    @Nullable
    private Bundle buildOptions(@NonNull ReadableMap extras) {
        if (extras.hasKey("options")) {
            return Arguments.toBundle(extras.getMap("options"));
        }
        return null;
    }

    @Nullable
    private Bundle buildProps(@NonNull ReadableMap extras) {
        if (extras.hasKey("props")) {
            return Arguments.toBundle(extras.getMap("props"));
        }
        return null;
    }

    private ReactManager getReactManager() {
        return ReactManager.get();
    }
}
