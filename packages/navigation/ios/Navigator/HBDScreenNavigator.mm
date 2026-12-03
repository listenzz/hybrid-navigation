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
    return @[@"present", @"presentLayout", @"dismiss", @"showModal", @"showModalLayout", @"hideModal", @"close"];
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

    BOOL closeSelf = [action isEqualToString:@"close"];
    if (closeSelf || [action isEqualToString:@"dismiss"] || [action isEqualToString:@"hideModal"]) {
        NSDictionary *result = closeSelf ? extras[@"result"] : nil;
        [self handleDismissWithViewController:vc closeSelf:closeSelf selfOnly:(closeSelf || [extras[@"target"] isEqual:@"self"]) result:result retryCount:0 completion:completion];
        return;
    }

    if ([action isEqualToString:@"showModal"]) {
        [self handleShowModalWithViewController:vc extras:extras completion:completion];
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

- (NSString *)resolvedSceneIdForViewController:(UIViewController *)vc {
    HBDViewController *primary = [[HBDReactBridgeManager get] primaryViewControllerWithViewController:vc];
    if (primary.hbd_sceneId.length > 0) {
        return primary.hbd_sceneId;
    }
    return vc.hbd_sceneId;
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

    NSString *sceneId = [self resolvedSceneIdForViewController:vc];
    [presenting presentViewController:nav animated:YES completion:^{
        completion(HBDDispatchResultOkWithSceneId(sceneId));
    }];
}

- (UIViewController *)modalHostViewControllerForViewController:(UIViewController *)vc {
    UIViewController *host = vc;
    while (host.parentViewController != nil) {
        host = host.parentViewController;
    }
    return host;
}

- (void)handleDismissWithViewController:(UIViewController *)vc
                             closeSelf:(BOOL)closeSelf
                              selfOnly:(BOOL)selfOnly
                                result:(NSDictionary *)result
                            retryCount:(NSUInteger)retryCount
                            completion:(HBDDispatchCompletion)completion {
    UIViewController *host = [self modalHostViewControllerForViewController:vc];
    UIViewController *presented = host.presentedViewController;
    if (selfOnly && presented) {
        completion(HBDDispatchResultFail(HBDDispatchCodeCovered, @"Target scene is covered by a presented scene."));
        return;
    }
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
                [self handleDismissWithViewController:vc closeSelf:closeSelf selfOnly:selfOnly result:result retryCount:retryCount + 1 completion:completion];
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

    if (closeSelf) {
        UINavigationController *popStack = nil;
        for (UIViewController *child = vc; child.parentViewController; child = child.parentViewController) {
            if (![child.parentViewController isKindOfClass:UINavigationController.class]) {
                continue;
            }
            UINavigationController *stack = (UINavigationController *)child.parentViewController;
            if (stack.topViewController != child) {
                completion(HBDDispatchResultFail(HBDDispatchCodeCovered, @"Target scene is covered in its stack."));
                return;
            }
            if (!popStack && stack.viewControllers.count > 1) {
                popStack = stack;
            }
        }
        if (popStack) {
            if (popStack.transitionCoordinator) {
                completion(HBDDispatchResultFail(HBDDispatchCodeNotReady, @"Navigation stack is transitioning."));
                return;
            }
            UIViewController *top = popStack.topViewController;
            NSInteger oldCode = top.hbd_resultCode;
            NSDictionary *oldData = top.hbd_resultData;
            [self applyCloseResult:result toViewController:top];
            [[HBDReactBridgeManager get] handleNavigationWithViewController:top action:@"pop" extras:@{} completion:^(NSDictionary *reply) {
                if ([popStack.viewControllers containsObject:top]) {
                    if (result) {
                        [top hbd_setLocalResultCode:oldCode resultData:oldData];
                    }
                    completion(HBDDispatchResultFail(HBDDispatchCodeNotReady, @"Target scene was not popped."));
                    return;
                }
                completion(reply);
            }];
            return;
        }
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
        [self applyCloseResult:result toViewController:target];
        HBDViewController *revealed = [[HBDReactBridgeManager get] primaryViewControllerWithViewController:presenter];
        if (revealed != nil) {
            [[HBDOrientationCoordinator shared] applyOrientationForViewController:revealed];
        }
        completion(HBDDispatchResultOk());
    }];
}

- (void)applyCloseResult:(NSDictionary *)result toViewController:(UIViewController *)vc {
    if ([result[@"code"] isKindOfClass:NSNumber.class]) {
        NSDictionary *data = result[@"data"];
        [vc hbd_setLocalResultCode:[result[@"code"] integerValue] resultData:[data isKindOfClass:NSDictionary.class] ? data : nil];
    }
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

    NSString *sceneId = [self resolvedSceneIdForViewController:vc];
    [presenting presentViewController:vc animated:NO completion:^{
        completion(HBDDispatchResultOkWithSceneId(sceneId));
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

    NSString *sceneId = [self resolvedSceneIdForViewController:vc];
    [presenting presentViewController:vc animated:YES completion:^{
        completion(HBDDispatchResultOkWithSceneId(sceneId));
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

    NSString *sceneId = [self resolvedSceneIdForViewController:vc];
    [presenting presentViewController:vc animated:NO completion:^{
        completion(HBDDispatchResultOkWithSceneId(sceneId));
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
