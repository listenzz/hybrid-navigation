#import "HBDScreenNavigator.h"

#import "HBDNavigationController.h"
#import "HBDOrientationCoordinator.h"
#import "HBDReactBridgeManager.h"
#import "HBDViewController.h"
#import "UIViewController+HBD.h"

#import <React/RCTLog.h>

@implementation HBDScreenNavigator

- (NSString *)name {
    return @"screen";
}

- (NSArray<NSString *> *)supportActions {
    return @[@"present", @"presentLayout", @"dismiss", @"showModal", @"showModalLayout", @"hideModal"];
}

- (UIViewController *)viewControllerWithLayout:(NSDictionary *)layout {
    NSDictionary *model = layout[self.name];
    if (!model) {
        return nil;
    }

    NSString *moduleName = model[@"moduleName"];
    NSDictionary *props = model[@"props"];
    NSDictionary *options = model[@"options"];
    return [[HBDReactBridgeManager get] viewControllerWithModuleName:moduleName props:props options:options];
}

- (NSDictionary *)routeGraphWithViewController:(UIViewController *)vc {
    if (![vc isKindOfClass:[HBDViewController class]]) {
        return nil;
    }

    HBDViewController *screen = (HBDViewController *)vc;
    return @{
        @"layout": @"screen",
        @"sceneId": screen.hbd_sceneId,
        @"moduleName": RCTNullIfNil(screen.moduleName),
        @"mode": [screen hbd_mode],
    };
}

- (HBDViewController *)primaryViewControllerWithViewController:(UIViewController *)vc {
    if ([vc isKindOfClass:[HBDViewController class]]) {
        return (HBDViewController *)vc;
    }
    return nil;
}

- (void)handleNavigationWithViewController:(UIViewController *)vc action:(NSString *)action extras:(NSDictionary *)extras completion:(HBDDispatchCompletion)completion {
    if ([action isEqualToString:@"present"]) {
        [self handlePresentWithViewController:vc extras:extras completion:completion];
        return;
    }

    if ([action isEqualToString:@"dismiss"]) {
        [self handleDismissWithViewController:vc completion:completion];
        return;
    }

    if ([action isEqualToString:@"showModal"]) {
        [self handleShowModalWithViewController:vc extras:extras completion:completion];
        return;
    }

    if ([action isEqualToString:@"hideModal"]) {
        [self handleDismissWithViewController:vc completion:completion];
        return;
    }

    if ([action isEqualToString:@"presentLayout"]) {
        [self handlePresentLayoutWithViewController:vc extras:extras completion:completion];
        return;
    }

    if ([action isEqualToString:@"showModalLayout"]) {
        [self handleShowModalLayoutWithViewController:vc extras:extras completion:completion];
        return;
    }

    completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, [NSString stringWithFormat:@"Unsupported screen action: %@", action]));
}

- (BOOL)isInsideModalViewController:(UIViewController *)vc {
    UIViewController *current = vc;
    while (current != nil) {
        if (current.modalPresentationStyle == UIModalPresentationOverFullScreen) {
            return YES;
        }
        current = current.parentViewController;
    }
    return NO;
}

- (void)handlePresentWithViewController:(UIViewController *)presenting extras:(NSDictionary *)extras completion:(HBDDispatchCompletion)completion {
    if ([self isInsideModalViewController:presenting]) {
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Cannot present a scene on top of a modal."));
        return;
    }
    if (![presenting hbd_canPresentViewController]) {
        completion(HBDDispatchResultFail(HBDDispatchCodeAlreadyPresenting, @"Target scene is already presenting another scene."));
        return;
    }

    UIViewController *vc = [self viewControllerWithExtras:extras];
    if (!vc) {
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Unable to create presented screen."));
        return;
    }
    NSInteger requestCode = [extras[@"requestCode"] integerValue];
    HBDNavigationController *nav = [[HBDNavigationController alloc] initWithRootViewController:vc];
    nav.modalPresentationStyle = UIModalPresentationCurrentContext;
    [nav setHbd_requestCode:requestCode];
    [vc setHbd_requestCode:requestCode];
    [vc setHbd_presentingSceneId:presenting.hbd_sceneId];

    [presenting presentViewController:nav animated:YES completion:^{
        completion(HBDDispatchResultOk());
    }];
}

- (UIViewController *)modalHostViewControllerForViewController:(UIViewController *)vc {
    UIViewController *host = vc;
    while (host.parentViewController != nil) {
        host = host.parentViewController;
    }
    return host;
}

- (void)handleDismissWithViewController:(UIViewController *)vc completion:(HBDDispatchCompletion)completion {
    [self handleDismissWithViewController:vc retryCount:0 completion:completion];
}

- (void)handleDismissWithViewController:(UIViewController *)vc retryCount:(NSUInteger)retryCount completion:(HBDDispatchCompletion)completion {
    UIViewController *host = [self modalHostViewControllerForViewController:vc];
    UIViewController *presented = host.presentedViewController;
    UIViewController *transitioning = nil;
    if (host.isBeingPresented || host.isBeingDismissed) {
        transitioning = host;
    } else if (presented.isBeingPresented || presented.isBeingDismissed) {
        transitioning = presented;
    }
    if (transitioning) {
        HBDReactBridgeManager *manager = [HBDReactBridgeManager get];
        NSUInteger commandId = manager.activeCommandId;
        dispatch_block_t retry = ^{
            if (commandId == 0 || manager.activeCommandId == commandId) {
                [self handleDismissWithViewController:vc retryCount:retryCount + 1 completion:completion];
            }
        };
        id<UIViewControllerTransitionCoordinator> coordinator = transitioning.transitionCoordinator;
        if (coordinator) {
            [coordinator animateAlongsideTransition:nil completion:^(id<UIViewControllerTransitionCoordinatorContext> context) {
                dispatch_async(dispatch_get_main_queue(), retry);
            }];
        } else if (retryCount < 3) {
            dispatch_async(dispatch_get_main_queue(), retry);
        } else {
            completion(HBDDispatchResultFail(HBDDispatchCodeNotReady, @"Dismiss transition is still in progress."));
        }
        return;
    }

    UIViewController *target = presented ?: host;
    UIViewController *presenter = target.presentingViewController;
    if (!presenter) {
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Nothing to dismiss."));
        return;
    }

    BOOL animated = target.modalPresentationStyle != UIModalPresentationOverFullScreen;
    if (animated && target == host && [vc isKindOfClass:[HBDViewController class]]) {
        animated = ((HBDViewController *)vc).animatedTransition;
    }
    [presenter dismissViewControllerAnimated:animated completion:^{
        if (target.presentingViewController != nil) {
            completion(HBDDispatchResultFail(HBDDispatchCodeNotReady, @"Target scene was not dismissed."));
            return;
        }
        HBDViewController *revealed = [[HBDReactBridgeManager get] primaryViewControllerWithViewController:presenter];
        if (revealed != nil) {
            [[HBDOrientationCoordinator shared] applyOrientationForViewController:revealed];
        }
        completion(HBDDispatchResultOk());
    }];
}

- (void)handleShowModalWithViewController:(UIViewController *)presenting extras:(NSDictionary *)extras completion:(HBDDispatchCompletion)completion {
    if (![presenting hbd_canPresentViewController]) {
        completion(HBDDispatchResultFail(HBDDispatchCodeAlreadyPresenting, @"Target scene is already presenting another scene."));
        return;
    }

    UIViewController *vc = [self viewControllerWithExtras:extras];
    if (!vc) {
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Unable to create modal screen."));
        return;
    }
    NSInteger requestCode = [extras[@"requestCode"] integerValue];
    vc.modalPresentationStyle = UIModalPresentationOverFullScreen;
    vc.modalTransitionStyle = UIModalTransitionStyleCrossDissolve;
    [vc setHbd_requestCode:requestCode];
    [vc setHbd_presentingSceneId:presenting.hbd_sceneId];

    [presenting presentViewController:vc animated:NO completion:^{
        completion(HBDDispatchResultOk());
    }];
}

- (void)handlePresentLayoutWithViewController:(UIViewController *)presenting extras:(NSDictionary *)extras completion:(HBDDispatchCompletion)completion {
    if ([self isInsideModalViewController:presenting]) {
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Cannot present a scene on top of a modal."));
        return;
    }
    if (![presenting hbd_canPresentViewController]) {
        completion(HBDDispatchResultFail(HBDDispatchCodeAlreadyPresenting, @"Target scene is already presenting another scene."));
        return;
    }

    NSDictionary *layout = extras[@"layout"];
    NSInteger requestCode = [extras[@"requestCode"] integerValue];
    UIViewController *vc = [[HBDReactBridgeManager get] viewControllerWithLayout:layout];
    if (!vc) {
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Unable to create presented layout."));
        return;
    }
    [vc setHbd_requestCode:requestCode];
    [vc setHbd_presentingSceneId:presenting.hbd_sceneId];
    vc.modalPresentationStyle = UIModalPresentationCurrentContext;

    [presenting presentViewController:vc animated:YES completion:^{
        completion(HBDDispatchResultOk());
    }];
}

- (void)handleShowModalLayoutWithViewController:(UIViewController *)presenting extras:(NSDictionary *)extras completion:(HBDDispatchCompletion)completion {
    if (![presenting hbd_canPresentViewController]) {
        completion(HBDDispatchResultFail(HBDDispatchCodeAlreadyPresenting, @"Target scene is already presenting another scene."));
        return;
    }

    NSInteger requestCode = [extras[@"requestCode"] integerValue];
    NSDictionary *layout = extras[@"layout"];
    UIViewController *vc = [[HBDReactBridgeManager get] viewControllerWithLayout:layout];
    if (!vc) {
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Unable to create modal layout."));
        return;
    }
    vc.modalPresentationStyle = UIModalPresentationOverFullScreen;
    vc.modalTransitionStyle = UIModalTransitionStyleCrossDissolve;
    [vc setHbd_requestCode:requestCode];
    [vc setHbd_presentingSceneId:presenting.hbd_sceneId];

    [presenting presentViewController:vc animated:NO completion:^{
        completion(HBDDispatchResultOk());
    }];
}

- (UIViewController *)viewControllerWithExtras:(NSDictionary *)extras {
    NSString *moduleName = extras[@"moduleName"];
    if (!moduleName) {
        return nil;
    }
    NSDictionary *props = extras[@"props"];
    NSDictionary *options = extras[@"options"];
    return [[HBDReactBridgeManager get] viewControllerWithModuleName:moduleName props:props options:options];
}

- (void)invalidate {
    //
}

@end
