#import "HBDOrientationCoordinator.h"

#import "HBDGlobalStyle.h"
#import "HBDReactBridgeManager.h"
#import "HBDViewController.h"
#import "UIViewController+HBD.h"

HBDScreenOrientation HBDScreenOrientationFromString(NSString * _Nullable value) {
    if (![value isKindOfClass:[NSString class]]) {
        return HBDScreenOrientationUnspecified;
    }
    if ([value isEqualToString:@"portrait"]) {
        return HBDScreenOrientationPortrait;
    }
    if ([value isEqualToString:@"landscape"]) {
        return HBDScreenOrientationLandscape;
    }
    if ([value isEqualToString:@"auto"]) {
        return HBDScreenOrientationAuto;
    }
    return HBDScreenOrientationUnspecified;
}

@interface HBDOrientationCoordinator ()

@property(nonatomic, strong, nullable) NSNumber *activeMask;
@property(nonatomic, assign) NSUInteger deferredGeneration;

@end

@implementation HBDOrientationCoordinator

+ (instancetype)shared {
    static dispatch_once_t onceToken;
    static HBDOrientationCoordinator *coordinator;
    dispatch_once(&onceToken, ^{
        coordinator = [[self alloc] init];
    });
    return coordinator;
}

- (UIInterfaceOrientationMask)maskForOrientation:(HBDScreenOrientation)orientation {
    switch (orientation) {
        case HBDScreenOrientationLandscape:
            return UIInterfaceOrientationMaskLandscape;
        case HBDScreenOrientationAuto:
            if ([UIDevice currentDevice].userInterfaceIdiom == UIUserInterfaceIdiomPad) {
                return UIInterfaceOrientationMaskAll;
            }
            return UIInterfaceOrientationMaskAllButUpsideDown;
        case HBDScreenOrientationPortrait:
        case HBDScreenOrientationUnspecified:
            return UIInterfaceOrientationMaskPortrait;
    }
}

- (UIInterfaceOrientationMask)supportedInterfaceOrientationsForWindow:(nullable UIWindow *)window {
    if (self.activeMask != nil) {
        return (UIInterfaceOrientationMask)[self.activeMask unsignedIntegerValue];
    }
    return [self maskForOrientation:[HBDGlobalStyle globalStyle].defaultOrientation];
}

- (HBDScreenOrientation)resolvedOrientationForViewController:(HBDViewController *)viewController {
    return [self resolvedOrientationForViewController:viewController visited:[NSMutableSet set]];
}

- (nullable UIViewController *)modalContainerForViewController:(UIViewController *)viewController {
    UIViewController *current = viewController;
    while (current != nil) {
        if (current.modalPresentationStyle == UIModalPresentationOverFullScreen) {
            return current;
        }
        current = current.parentViewController;
    }
    return nil;
}

- (HBDScreenOrientation)resolvedOrientationForViewController:(HBDViewController *)viewController
                                                     visited:(NSMutableSet<UIViewController *> *)visited {
    if (!viewController || [visited containsObject:viewController]) {
        return [HBDGlobalStyle globalStyle].defaultOrientation;
    }
    [visited addObject:viewController];

    HBDScreenOrientation explicitOrientation = viewController.screenOrientation;
    if (explicitOrientation != HBDScreenOrientationUnspecified) {
        return explicitOrientation;
    }

    UIViewController *modalContainer = [self modalContainerForViewController:viewController];
    if (modalContainer != nil) {
        HBDScreenOrientation inherited = [self modalInheritedOrientationForViewController:viewController
                                                                           modalContainer:modalContainer
                                                                                  visited:visited];
        if (inherited != HBDScreenOrientationUnspecified) {
            return inherited;
        }
        UIWindow *window = [self windowForViewController:viewController];
        UIInterfaceOrientationMask activeMask = [self supportedInterfaceOrientationsForWindow:window];
        if (activeMask == UIInterfaceOrientationMaskLandscape) {
            return HBDScreenOrientationLandscape;
        }
        if (activeMask == UIInterfaceOrientationMaskAll || activeMask == UIInterfaceOrientationMaskAllButUpsideDown) {
            return HBDScreenOrientationAuto;
        }
        return HBDScreenOrientationPortrait;
    }

    return [HBDGlobalStyle globalStyle].defaultOrientation;
}

- (HBDScreenOrientation)modalInheritedOrientationForViewController:(HBDViewController *)modalVC
                                                    modalContainer:(UIViewController *)modalContainer
                                                           visited:(NSMutableSet<UIViewController *> *)visited {
    NSString *presentingSceneId = modalVC.hbd_presentingSceneId;
    if (presentingSceneId.length == 0 && modalContainer != modalVC) {
        presentingSceneId = modalContainer.hbd_presentingSceneId;
    }
    if (presentingSceneId.length > 0) {
        UIViewController *presenting = [[HBDReactBridgeManager get] viewControllerBySceneId:presentingSceneId];
        if ([presenting isKindOfClass:[HBDViewController class]] && presenting != modalVC && ![visited containsObject:presenting]) {
            return [self resolvedOrientationForViewController:(HBDViewController *)presenting visited:visited];
        }
        if (presenting && presenting != modalVC && presenting != modalContainer) {
            HBDViewController *primary = [[HBDReactBridgeManager get] primaryViewControllerInHierarchy:presenting];
            if (primary && primary != modalVC && ![visited containsObject:primary]) {
                return [self resolvedOrientationForViewController:primary visited:visited];
            }
        }
    }

    UIViewController *presentingVC = modalContainer.presentingViewController ?: modalVC.presentingViewController;
    if (presentingVC && presentingVC != modalVC && presentingVC != modalContainer) {
        HBDViewController *primary = [[HBDReactBridgeManager get] primaryViewControllerInHierarchy:presentingVC];
        if (primary && primary != modalVC && ![visited containsObject:primary]) {
            return [self resolvedOrientationForViewController:primary visited:visited];
        }
        if ([presentingVC isKindOfClass:[HBDViewController class]] && ![visited containsObject:presentingVC]) {
            return [self resolvedOrientationForViewController:(HBDViewController *)presentingVC visited:visited];
        }
    }

    return HBDScreenOrientationUnspecified;
}

- (void)applyOrientationForViewController:(HBDViewController *)viewController {
    [self applyOrientationForViewController:viewController allowDeferredModal:YES];
}

- (void)applyOrientationForViewController:(HBDViewController *)viewController
                       allowDeferredModal:(BOOL)allowDeferredModal {
    if (!viewController) {
        return;
    }
    HBDViewController *primary = [[HBDReactBridgeManager get] primaryViewController];
    if (primary != nil && primary != viewController && !primary.isBeingDismissed) {
        if ([self modalContainerForViewController:primary] != nil && primary.screenOrientation == HBDScreenOrientationUnspecified) {
            [self applyOrientationForViewController:primary allowDeferredModal:allowDeferredModal];
        }
        return;
    }

    UIWindow *window = [self windowForViewController:viewController];
    UIWindowScene *windowScene = [self windowSceneForViewController:viewController window:window];
    if (!windowScene) {
        return;
    }

    HBDScreenOrientation targetOrientation = [self resolvedOrientationForViewController:viewController];
    UIInterfaceOrientationMask targetMask = [self maskForOrientation:targetOrientation];
    UIInterfaceOrientationMask previousMask = [self supportedInterfaceOrientationsForWindow:window];
    UIInterfaceOrientation current = windowScene.interfaceOrientation;
    BOOL currentSupported = ((1 << current) & targetMask) != 0;

    // Non-animated modal presentation runs with UIView animations disabled; defer one runloop turn so rotation animates.
    UIViewController *modalContainer = [self modalContainerForViewController:viewController];
    if (allowDeferredModal && modalContainer != nil &&
        (modalContainer.isBeingPresented || viewController.isBeingPresented || ![UIView areAnimationsEnabled]) &&
        (!currentSupported || targetMask != previousMask)) {
        NSUInteger generation = ++self.deferredGeneration;
        __weak HBDOrientationCoordinator *weakSelf = self;
        __weak HBDViewController *weakVC = viewController;
        __weak UIViewController *weakModal = modalContainer;
        dispatch_async(dispatch_get_main_queue(), ^{
            HBDOrientationCoordinator *strongSelf = weakSelf;
            HBDViewController *strongVC = weakVC;
            UIViewController *strongModal = weakModal;
            if (!strongSelf || !strongVC || !strongModal || strongSelf.deferredGeneration != generation) {
                return;
            }
            if (strongVC.isBeingDismissed || strongModal.isBeingDismissed ||
                !strongVC.isViewLoaded || !strongVC.view.window) {
                return;
            }
            UIViewController *presentedOnModal = strongModal.presentedViewController;
            if (presentedOnModal && !presentedOnModal.isBeingDismissed) {
                return;
            }
            [strongSelf applyOrientationForViewController:strongVC allowDeferredModal:NO];
        });
        return;
    }

    self.deferredGeneration += 1;
    self.activeMask = @(targetMask);

    if (!currentSupported) {
        [viewController.view endEditing:YES];
        [viewController.navigationController.view endEditing:YES];
        for (UIWindow *sceneWindow in windowScene.windows) {
            [sceneWindow endEditing:YES];
        }
    }

    if (@available(iOS 16.0, *)) {
        UIViewController *controller = viewController;
        while (controller != nil) {
            [controller setNeedsUpdateOfSupportedInterfaceOrientations];
            controller = controller.parentViewController;
        }
        UIViewController *rootViewController = window.rootViewController ?: windowScene.keyWindow.rootViewController;
        if (rootViewController != nil) {
            [rootViewController setNeedsUpdateOfSupportedInterfaceOrientations];
        }

        if (!currentSupported) {
            UIInterfaceOrientationMask requestMask = targetMask;
            if (targetOrientation == HBDScreenOrientationLandscape && !UIInterfaceOrientationIsLandscape(current)) {
                requestMask = ([UIDevice currentDevice].orientation == UIDeviceOrientationLandscapeRight)
                    ? UIInterfaceOrientationMaskLandscapeLeft
                    : UIInterfaceOrientationMaskLandscapeRight;
            }
            UIWindowSceneGeometryPreferencesIOS *geometryPreferences =
                [[UIWindowSceneGeometryPreferencesIOS alloc] initWithInterfaceOrientations:requestMask];
            [windowScene requestGeometryUpdateWithPreferences:geometryPreferences errorHandler:^(NSError * _Nonnull error) {
#if DEBUG
                if (error) {
                    NSLog(@"Failed to update geometry with UIInterfaceOrientationMask: %@", error);
                }
#endif
            }];
        }
    } else if (!currentSupported) {
        UIInterfaceOrientation desiredOrientation = UIInterfaceOrientationPortrait;
        if (targetOrientation == HBDScreenOrientationLandscape) {
            desiredOrientation = ([UIDevice currentDevice].orientation == UIDeviceOrientationLandscapeRight)
                ? UIInterfaceOrientationLandscapeLeft
                : UIInterfaceOrientationLandscapeRight;
        }
        UIDevice *currentDevice = [UIDevice currentDevice];
        [currentDevice setValue:@(UIInterfaceOrientationUnknown) forKey:@"orientation"];
        [currentDevice setValue:@(desiredOrientation) forKey:@"orientation"];
        [UIViewController attemptRotationToDeviceOrientation];
    }
}

- (void)sceneOptionsDidUpdate:(HBDViewController *)viewController {
    if (!viewController.isViewLoaded || !viewController.view.window) {
        return;
    }
    HBDViewController *primary = [[HBDReactBridgeManager get] primaryViewController];
    if (!primary) {
        [self applyOrientationForViewController:viewController];
        return;
    }
    if (primary == viewController) {
        [self applyOrientationForViewController:viewController];
        return;
    }
    // If a transparent modal on top inherits orientation from the underlying scene, re-apply on the modal primary.
    if ([self modalContainerForViewController:primary] != nil && primary.screenOrientation == HBDScreenOrientationUnspecified) {
        [self applyOrientationForViewController:primary];
    }
}

- (BOOL)isWindowOrientationCompatibleForViewController:(HBDViewController *)viewController window:(UIWindow *)window {
    if (!window || window.bounds.size.width <= 0 || window.bounds.size.height <= 0) {
        return NO;
    }
    UIWindowScene *windowScene = [self windowSceneForViewController:viewController window:window];
    if (!windowScene) {
        return NO;
    }
    HBDScreenOrientation targetOrientation = [self resolvedOrientationForViewController:viewController];
    UIInterfaceOrientationMask targetMask = [self maskForOrientation:targetOrientation];
    UIInterfaceOrientation current = windowScene.interfaceOrientation;
    if (((1 << current) & targetMask) == 0) {
        return NO;
    }
    BOOL windowIsLandscape = window.bounds.size.width > window.bounds.size.height;
    if (UIInterfaceOrientationIsLandscape(current) != windowIsLandscape) {
        return NO;
    }
    if (targetOrientation == HBDScreenOrientationLandscape && !windowIsLandscape) {
        return NO;
    }
    if (targetOrientation == HBDScreenOrientationPortrait && windowIsLandscape) {
        return NO;
    }
    return YES;
}

- (nullable UIWindow *)windowForViewController:(UIViewController *)viewController {
    UIWindow *window = viewController.viewIfLoaded.window ?: viewController.navigationController.viewIfLoaded.window;
    if (window) {
        return window;
    }
    return [[HBDReactBridgeManager get] mainWindow];
}

- (nullable UIWindowScene *)windowSceneForViewController:(UIViewController *)viewController window:(nullable UIWindow *)window {
    if ([window.windowScene isKindOfClass:[UIWindowScene class]]) {
        return window.windowScene;
    }
    UIWindowScene *fallbackScene = nil;
    for (UIScene *scene in UIApplication.sharedApplication.connectedScenes) {
        if (![scene isKindOfClass:[UIWindowScene class]]) {
            continue;
        }
        UIWindowScene *windowScene = (UIWindowScene *)scene;
        if (windowScene.activationState == UISceneActivationStateForegroundActive) {
            return windowScene;
        }
        if (windowScene.activationState == UISceneActivationStateForegroundInactive || !fallbackScene) {
            fallbackScene = windowScene;
        }
    }
    return fallbackScene;
}

@end
