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
import com.reactnative.hybridnavigation.OrientationCoordinator;
import com.reactnative.hybridnavigation.ReactManager;
import com.reactnative.hybridnavigation.ReactStackFragment;
import com.reactnative.hybridnavigation.RemovalPlan;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class ScreenNavigator implements Navigator {

    final static String TAG = "Navigation";

    private final List<String> supportActions = Arrays.asList("present", "dismiss", "showModal", "close");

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
    public boolean handles(@NonNull AwesomeFragment fragment) {
        return getClass() == ScreenNavigator.class && fragment instanceof HybridFragment;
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
        if (!(fragment instanceof HybridFragment hybridFragment) || !fragment.isAdded()) {
            return null;
        }
        return hybridFragment;
    }

    @Nullable
    private StackFragment findPopStackForClose(@NonNull AwesomeFragment target, @NonNull AwesomeFragment host) {
        for (AwesomeFragment child = target; child != host; child = child.getParentAwesomeFragment()) {
            if (child.getParentAwesomeFragment() instanceof StackFragment stack) {
                if (stack.getRootFragment() != child) {
                    return stack;
                }
            }
        }
        return null;
    }

    @NonNull
    @Override
    public RemovalPlan planRemoval(@NonNull AwesomeFragment target, @NonNull String action, @NonNull ReadableMap extras) {
        if ("close".equals(action)) {
            if (FragmentHelper.isCoveredByPresentation(target) || FragmentHelper.isCoveredInContainers(target)) {
                return RemovalPlan.fail(DispatchResult.CODE_COVERED);
            }
            AwesomeFragment host = FragmentHelper.getModalHost(target);
            StackFragment popStack = findPopStackForClose(target, host);
            if (popStack != null) {
                return RemovalPlan.ok(FragmentHelper.collectLeafSceneIds(popStack.getTopFragment()), "pop", null);
            }
            if (host.getPresentingFragment() != null) {
                return RemovalPlan.ok(FragmentHelper.collectLeafSceneIds(host), "dismiss", "self");
            }
            return RemovalPlan.fail(DispatchResult.CODE_INVALID_ACTION);
        }

        if ("dismiss".equals(action)) {
            String targetMode = extras.hasKey("target") && !extras.isNull("target") ? extras.getString("target") : null;
            AwesomeFragment host = FragmentHelper.getModalHost(target);
            AwesomeFragment above = host.getPresentedFragment();
            if ("self".equals(targetMode)) {
                if (above != null) {
                    return RemovalPlan.fail(DispatchResult.CODE_COVERED);
                }
                if (host.getPresentingFragment() == null) {
                    return RemovalPlan.fail(DispatchResult.CODE_INVALID_ACTION);
                }
                return RemovalPlan.ok(FragmentHelper.collectLeafSceneIds(host), "dismiss", "self");
            }
            if ("presented".equals(targetMode) || above != null) {
                if (above == null) {
                    return RemovalPlan.fail(DispatchResult.CODE_INVALID_ACTION);
                }
                List<AwesomeFragment> chain = new ArrayList<>();
                AwesomeFragment cursor = above;
                while (cursor != null && !chain.contains(cursor)) {
                    chain.add(cursor);
                    cursor = cursor.getPresentedFragment();
                }
                List<String> sceneIds = new ArrayList<>();
                for (int i = chain.size() - 1; i >= 0; i--) {
                    FragmentHelper.collectLeafSceneIds(chain.get(i), sceneIds);
                }
                return RemovalPlan.ok(sceneIds, "dismiss", "presented");
            }
            if (host.getPresentingFragment() == null) {
                return RemovalPlan.fail(DispatchResult.CODE_INVALID_ACTION);
            }
            return RemovalPlan.ok(FragmentHelper.collectLeafSceneIds(host), "dismiss", "self");
        }

        return RemovalPlan.noop();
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
            default:
                callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Unsupported screen action: " + action));
                break;
        }
    }

    private static boolean isInsideModal(@NonNull AwesomeFragment fragment) {
        AwesomeFragment current = fragment;
        while (current != null) {
            if (current.getPresentationStyle() == PresentationStyle.OverFullScreen) {
                return true;
            }
            current = current.getParentAwesomeFragment();
        }
        return false;
    }

    private static boolean isCoveredForPresentation(@NonNull AwesomeFragment presenting) {
        return FragmentHelper.isHidden(presenting) || FragmentHelper.isCoveredInContainers(presenting);
    }

    private void handleShowModal(@NonNull AwesomeFragment presenting, @NonNull ReadableMap extras, @NonNull Callback callback) {
        AwesomeFragment presented = presenting.getPresentedFragment();
        if (presented != null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_ALREADY_PRESENTING, "Target scene is already presenting another scene."));
            return;
        }
        if (isCoveredForPresentation(presenting)) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_COVERED, "Presenting scene is covered."));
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

    private boolean applyPendingResultIfPresent(@NonNull AwesomeFragment target, @NonNull ReadableMap extras) {
        if (!extras.hasKey("result") || extras.isNull("result")) {
            return false;
        }
        ReadableMap pendingResult = extras.getMap("result");
        if (pendingResult == null || !pendingResult.hasKey("code") || pendingResult.isNull("code")) {
            return false;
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
        return true;
    }

    @NonNull
    public static TransitionAnimation resolveDismissAnimation(@NonNull AwesomeFragment dismissedTarget, @Nullable AwesomeFragment revealedTarget) {
        if (isInsideModal(dismissedTarget)) {
            return TransitionAnimation.None;
        }
        ReactManager reactManager = ReactManager.get();
        HybridFragment dismissedPrimary = dismissedTarget instanceof HybridFragment hf
                ? hf
                : reactManager.primaryFragment(dismissedTarget);
        if (dismissedPrimary != null && !dismissedPrimary.shouldAnimatedTransition()) {
            return TransitionAnimation.None;
        }
        if (revealedTarget != null) {
            HybridFragment revealedPrimary = revealedTarget instanceof HybridFragment hf
                    ? hf
                    : reactManager.primaryFragment(revealedTarget);
            if (revealedPrimary != null) {
                OrientationCoordinator coordinator = revealedPrimary.getOrientationCoordinator();
                if (coordinator != null && coordinator.requiresOrientationChange(revealedPrimary)) {
                    return TransitionAnimation.None;
                }
            }
        }
        return TransitionAnimation.Present;
    }

    private void handleClose(@NonNull AwesomeFragment target, @NonNull ReadableMap extras, @NonNull Callback callback) {
        AwesomeFragment host = FragmentHelper.getModalHost(target);
        if (host.getPresentedFragment() != null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_COVERED, "Target scene is covered by a presented scene."));
            return;
        }
        if (FragmentHelper.isCoveredInContainers(target)) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_COVERED, "Target scene is covered in its container."));
            return;
        }

        StackFragment popStack = findPopStackForClose(target, host);
        if (popStack != null) {
            AwesomeFragment top = popStack.getTopFragment();
            if (top == null) {
                callback.invoke(DispatchResult.fail(DispatchResult.CODE_NOT_READY, "Target scene was not popped."));
                return;
            }
            boolean oldHasLocalResult = top.hasLocalResult();
            int oldCode = top.getResultCode();
            Bundle oldData = top.getResultData();
            boolean appliedResult = applyPendingResultIfPresent(top, extras);
            StackFragment finalPopStack = popStack;
            popStack.popFragment(() -> {
                if (top.isAdded() && finalPopStack.getTopFragment() == top) {
                    if (appliedResult) {
                        top.restoreLocalResult(oldHasLocalResult, oldCode, oldData);
                    }
                    callback.invoke(DispatchResult.fail(DispatchResult.CODE_NOT_READY, "Target scene was not popped."));
                    return;
                }
                callback.invoke(DispatchResult.ok());
            });
            return;
        }
        if (host.getPresentingFragment() == null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Target scene cannot be closed."));
            return;
        }
        AwesomeFragment dismissed = host;
        boolean oldHasLocalResult = dismissed.hasLocalResult();
        int oldCode = dismissed.getResultCode();
        Bundle oldData = dismissed.getResultData();
        boolean appliedResult = applyPendingResultIfPresent(dismissed, extras);
        TransitionAnimation animation = resolveDismissAnimation(target, host.getPresentingFragment());
        dismissed.dismissFragment(() -> {
            if (dismissed.isAdded()) {
                if (appliedResult) {
                    dismissed.restoreLocalResult(oldHasLocalResult, oldCode, oldData);
                }
                callback.invoke(DispatchResult.fail(DispatchResult.CODE_NOT_READY, "Target scene was not dismissed."));
                return;
            }
            callback.invoke(DispatchResult.ok());
        }, animation);
    }

    private void handleDismissInternal(@NonNull AwesomeFragment presented, @NonNull ReadableMap extras, @NonNull Callback callback) {
        String target = extras.hasKey("target") && !extras.isNull("target") ? extras.getString("target") : null;
        AwesomeFragment above = presented.getPresentedFragment();
        if ("self".equals(target) && above != null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_COVERED, "Target scene is covered by a presented scene."));
            return;
        }
        if ("presented".equals(target) && above == null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "No presented scene to dismiss."));
            return;
        }
        if (presented.getPresentingFragment() == null && above == null) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_INVALID_ACTION, "Nothing to dismiss."));
            return;
        }
        AwesomeFragment host = null;
        if (above == null) {
            host = presented;
            while (host.getParentAwesomeFragment() != null) {
                host = host.getParentAwesomeFragment();
            }
        }
        AwesomeFragment dismissedHost = host;
        AwesomeFragment targetToDismiss = above != null ? above : presented;
        AwesomeFragment revealedTarget = above != null
                ? presented
                : (dismissedHost != null ? dismissedHost.getPresentingFragment() : presented.getPresentingFragment());
        TransitionAnimation animation = resolveDismissAnimation(targetToDismiss, revealedTarget);

        boolean oldHasLocalResult = false;
        int oldCode = 0;
        Bundle oldData = null;
        boolean propagatedResult = false;
        if (dismissedHost != null && dismissedHost != presented && !dismissedHost.hasLocalResult() && presented.hasLocalResult()) {
            oldHasLocalResult = dismissedHost.hasLocalResult();
            oldCode = dismissedHost.getResultCode();
            oldData = dismissedHost.getResultData();
            dismissedHost.setLocalResult(presented.getResultCode(), presented.getResultData());
            propagatedResult = true;
        }
        boolean finalOldHasLocalResult = oldHasLocalResult;
        int finalOldCode = oldCode;
        Bundle finalOldData = oldData;
        boolean finalPropagatedResult = propagatedResult;
        AwesomeFragment dismissedCheckTarget = above != null ? above : (dismissedHost != null ? dismissedHost : presented);
        presented.dismissFragment(() -> {
            if (dismissedCheckTarget.isAdded()) {
                if (finalPropagatedResult && dismissedHost != null) {
                    dismissedHost.restoreLocalResult(finalOldHasLocalResult, finalOldCode, finalOldData);
                }
                callback.invoke(DispatchResult.fail(DispatchResult.CODE_NOT_READY, "Target scene was not dismissed."));
                return;
            }
            callback.invoke(DispatchResult.ok());
        }, animation);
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
        if (isCoveredForPresentation(presenting)) {
            callback.invoke(DispatchResult.fail(DispatchResult.CODE_COVERED, "Presenting scene is covered."));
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
        TransitionAnimation animation = (finalPresented instanceof HybridFragment hybridFragment && !hybridFragment.shouldAnimatedTransition())
                ? TransitionAnimation.None
                : TransitionAnimation.Present;
        presenting.presentFragment(stackFragment, requestCode, () -> callback.invoke(DispatchResult.ok(finalPresented.getSceneId())), animation);
    }

    private int getRequestCode(@NonNull ReadableMap extras) {
        if (extras.hasKey("requestCode") && !extras.isNull("requestCode")) {
            return extras.getInt("requestCode");
        }
        return 0;
    }

    private AwesomeFragment createFragmentWithExtras(@NonNull ReadableMap extras) {
        if (!extras.hasKey("moduleName") || extras.isNull("moduleName")) {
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
        if (extras.hasKey("options") && !extras.isNull("options")) {
            ReadableMap options = extras.getMap("options");
            if (options != null) {
                return Arguments.toBundle(options);
            }
        }
        return null;
    }

    @Nullable
    private Bundle buildProps(@NonNull ReadableMap extras) {
        if (extras.hasKey("props") && !extras.isNull("props")) {
            ReadableMap props = extras.getMap("props");
            if (props != null) {
                return Arguments.toBundle(props);
            }
        }
        return null;
    }

    private ReactManager getReactManager() {
        return ReactManager.get();
    }
}
