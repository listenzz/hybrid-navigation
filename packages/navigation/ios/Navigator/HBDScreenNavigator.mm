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
    return @[@"present", @"dismiss", @"showModal", @"close"];
}

- (BOOL)handlesViewController:(UIViewController *)vc {
    return [self isMemberOfClass:[HBDScreenNavigator class]] && [vc isKindOfClass:[HBDViewController class]];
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
        @"layout": self.name,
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

- (nullable UINavigationController *)popStackForCloseViewController:(UIViewController *)vc {
    for (UIViewController *child = vc; child.parentViewController; child = child.parentViewController) {
        if (![child.parentViewController isKindOfClass:UINavigationController.class]) {
            continue;
        }
        UINavigationController *stack = (UINavigationController *)child.parentViewController;
        if (stack.viewControllers.count > 1) {
            return stack;
        }
    }
    return nil;
}

- (nullable NSDictionary *)removalPlanWithViewController:(UIViewController *)vc action:(NSString *)action extras:(NSDictionary *)extras {
    if ([action isEqualToString:@"close"]) {
        if ([vc hbd_isCoveredByPresentation] || [vc hbd_isCoveredInContainers]) {
            return HBDRemovalPlan(HBDDispatchCodeCovered, @[], nil, nil);
        }
        UINavigationController *popStack = [self popStackForCloseViewController:vc];
        if (popStack) {
            return HBDRemovalPlan(HBDDispatchCodeOk, [popStack.topViewController hbd_collectLeafSceneIds], @"pop", nil);
        }
        UIViewController *host = [vc hbd_modalHostViewController];
        if (host.presentingViewController != nil) {
            return HBDRemovalPlan(HBDDispatchCodeOk, [host hbd_collectLeafSceneIds], @"dismiss", @"self");
        }
        return HBDRemovalPlan(HBDDispatchCodeInvalidAction, @[], nil, nil);
    }

    if ([action isEqualToString:@"dismiss"]) {
        UIViewController *host = [vc hbd_modalHostViewController];
        UIViewController *presented = host.presentedViewController;
        if (presented && (presented.isBeingDismissed || [presented isKindOfClass:[UIAlertController class]])) {
            presented = nil;
        }
        NSString *targetMode = [extras[@"target"] isKindOfClass:[NSString class]] ? extras[@"target"] : nil;
        if ([targetMode isEqualToString:@"self"]) {
            if (presented != nil) {
                return HBDRemovalPlan(HBDDispatchCodeCovered, @[], nil, nil);
            }
            if (host.presentingViewController == nil) {
                return HBDRemovalPlan(HBDDispatchCodeInvalidAction, @[], nil, nil);
            }
            return HBDRemovalPlan(HBDDispatchCodeOk, [host hbd_collectLeafSceneIds], @"dismiss", @"self");
        }
        if ([targetMode isEqualToString:@"presented"] || presented != nil) {
            if (presented == nil) {
                return HBDRemovalPlan(HBDDispatchCodeInvalidAction, @[], nil, nil);
            }
            NSMutableArray<UIViewController *> *chain = [NSMutableArray array];
            UIViewController *cursor = presented;
            while (cursor != nil && !cursor.isBeingDismissed && ![cursor isKindOfClass:[UIAlertController class]] && ![chain containsObject:cursor]) {
                [chain addObject:cursor];
                cursor = cursor.presentedViewController;
            }
            NSMutableArray<NSString *> *sceneIds = [NSMutableArray array];
            for (NSInteger i = (NSInteger)chain.count - 1; i >= 0; i--) {
                [sceneIds addObjectsFromArray:[chain[(NSUInteger)i] hbd_collectLeafSceneIds]];
            }
            return HBDRemovalPlan(HBDDispatchCodeOk, sceneIds, @"dismiss", @"presented");
        }
        if (host.presentingViewController == nil) {
            return HBDRemovalPlan(HBDDispatchCodeInvalidAction, @[], nil, nil);
        }
        return HBDRemovalPlan(HBDDispatchCodeOk, [host hbd_collectLeafSceneIds], @"dismiss", @"self");
    }

    return HBDRemovalPlan(@"noop", @[], nil, nil);
}

- (nullable UIViewController *)presentedNavigationViewControllerForHost:(UIViewController *)host {
    UIViewController *presented = host.presentedViewController;
    if (presented && [presented isKindOfClass:[UIAlertController class]]) {
        return nil;
    }
    return presented;
}

- (void)handleNavigationWithViewController:(UIViewController *)vc action:(NSString *)action extras:(NSDictionary *)extras completion:(HBDDispatchCompletion)completion {
    if ([action isEqualToString:@"present"]) {
        [self handlePresentWithViewController:vc extras:extras completion:completion];
        return;
    }

    BOOL closeSelf = [action isEqualToString:@"close"];
    if (closeSelf || [action isEqualToString:@"dismiss"]) {
        NSDictionary *result = (closeSelf && [extras[@"result"] isKindOfClass:[NSDictionary class]]) ? extras[@"result"] : nil;
        NSString *targetMode = [extras[@"target"] isKindOfClass:[NSString class]] ? extras[@"target"] : nil;
        BOOL selfOnly = closeSelf || [targetMode isEqualToString:@"self"];
        BOOL explicitPresentedOnly = !closeSelf && [targetMode isEqualToString:@"presented"];
        UIViewController *host = [vc hbd_modalHostViewController];
        UIViewController *presented = [self presentedNavigationViewControllerForHost:host];
        BOOL presentedOnly = explicitPresentedOnly || (!selfOnly && presented != nil);
        [self handleDismissWithViewController:vc
                                    closeSelf:closeSelf
                                     selfOnly:selfOnly
                                presentedOnly:presentedOnly
                        explicitPresentedOnly:explicitPresentedOnly
                                       result:result
                                   retryCount:0
                                   completion:completion];
        return;
    }

    if ([action isEqualToString:@"showModal"]) {
        [self handleShowModalWithViewController:vc extras:extras completion:completion];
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

- (BOOL)preparePresentingViewController:(UIViewController *)presenting
                             retryCount:(NSUInteger)retryCount
                                  retry:(void (^)(NSUInteger nextRetry))retryBlock
                             completion:(HBDDispatchCompletion)completion {
    UIViewController *presented = presenting.presentedViewController;
    UIViewController *transitioning = nil;
    if (presenting.isBeingPresented || presenting.isBeingDismissed) {
        transitioning = presenting;
    } else if (presented && presented.isBeingDismissed) {
        transitioning = presented;
    } else if (presented && presented.isBeingPresented) {
        completion(HBDDispatchResultFail(HBDDispatchCodeAlreadyPresenting, @"Target scene is already presenting another scene."));
        return NO;
    }

    if (transitioning) {
        HBDReactBridgeManager *manager = [HBDReactBridgeManager get];
        [manager waitForTransitionOnViewController:transitioning
                                         commandId:manager.activeCommandId
                                        retryCount:retryCount
                                            action:^{
            retryBlock(retryCount + 1);
        } onTimeout:^{
            completion(HBDDispatchResultFail(HBDDispatchCodeNotReady, @"Presentation transition is still in progress."));
        }];
        return NO;
    }

    if (![presenting hbd_canPresentViewController]) {
        completion(HBDDispatchResultFail(HBDDispatchCodeAlreadyPresenting, @"Target scene is already presenting another scene."));
        return NO;
    }

    if (!presenting.viewIfLoaded.window || [presenting hbd_isCoveredInContainers]) {
        completion(HBDDispatchResultFail(HBDDispatchCodeCovered, @"Presenting scene is covered or not attached to a window."));
        return NO;
    }

    return YES;
}

- (void)handlePresentWithViewController:(UIViewController *)presenting extras:(NSDictionary *)extras completion:(HBDDispatchCompletion)completion {
    [self handlePresentWithViewController:presenting extras:extras retryCount:0 completion:completion];
}

- (void)handlePresentWithViewController:(UIViewController *)presenting extras:(NSDictionary *)extras retryCount:(NSUInteger)retryCount completion:(HBDDispatchCompletion)completion {
    if ([self isInsideModalViewController:presenting]) {
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Cannot present a scene on top of a modal."));
        return;
    }
    if (![self preparePresentingViewController:presenting retryCount:retryCount retry:^(NSUInteger nextRetry) {
        [self handlePresentWithViewController:presenting extras:extras retryCount:nextRetry completion:completion];
    } completion:completion]) {
        return;
    }

    UIViewController *vc = [self viewControllerWithExtras:extras];
    if (!vc) {
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Unable to create presented screen."));
        return;
    }
    NSInteger requestCode = [extras[@"requestCode"] isKindOfClass:[NSNumber class]] ? [extras[@"requestCode"] integerValue] : 0;
    HBDNavigationController *nav = [[HBDNavigationController alloc] initWithRootViewController:vc];
    nav.modalPresentationStyle = UIModalPresentationCurrentContext;
    [nav setHbd_requestCode:requestCode];
    [vc setHbd_requestCode:requestCode];
    [vc setHbd_presentingSceneId:presenting.hbd_sceneId];

    BOOL animated = YES;
    if ([vc isKindOfClass:[HBDViewController class]]) {
        HBDViewController *hbdvc = (HBDViewController *)vc;
        animated = hbdvc.animatedTransition || hbdvc.screenOrientation == HBDScreenOrientationLandscape;
    }

    NSString *sceneId = [self resolvedSceneIdForViewController:vc];
    [presenting presentViewController:nav animated:animated completion:^{
        completion(HBDDispatchResultOkWithSceneId(sceneId));
    }];
}

- (void)handleDismissWithViewController:(UIViewController *)vc
                              closeSelf:(BOOL)closeSelf
                               selfOnly:(BOOL)selfOnly
                          presentedOnly:(BOOL)presentedOnly
                  explicitPresentedOnly:(BOOL)explicitPresentedOnly
                                 result:(NSDictionary *)result
                             retryCount:(NSUInteger)retryCount
                             completion:(HBDDispatchCompletion)completion {
    UIViewController *host = [vc hbd_modalHostViewController];
    UIViewController *rawPresented = host.presentedViewController;
    UIViewController *presented = [self presentedNavigationViewControllerForHost:host];
    UIViewController *transitioning = nil;
    if (host.isBeingPresented || host.isBeingDismissed) {
        transitioning = host;
    } else if (rawPresented.isBeingDismissed || (!selfOnly && presented.isBeingPresented)) {
        transitioning = rawPresented;
    }
    if (transitioning) {
        HBDReactBridgeManager *manager = [HBDReactBridgeManager get];
        [manager waitForTransitionOnViewController:transitioning
                                         commandId:manager.activeCommandId
                                        retryCount:retryCount
                                            action:^{
            [self handleDismissWithViewController:vc
                                        closeSelf:closeSelf
                                         selfOnly:selfOnly
                                    presentedOnly:presentedOnly
                            explicitPresentedOnly:explicitPresentedOnly
                                           result:result
                                       retryCount:retryCount + 1
                                       completion:completion];
        } onTimeout:^{
            completion(HBDDispatchResultFail(HBDDispatchCodeNotReady, @"Dismiss transition is still in progress."));
        }];
        return;
    }
    if (selfOnly && presented) {
        completion(HBDDispatchResultFail(HBDDispatchCodeCovered, @"Target scene is covered by a presented scene."));
        return;
    }
    if (presentedOnly && !presented) {
        if (explicitPresentedOnly && retryCount == 0) {
            completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"No presented scene to dismiss."));
        } else {
            completion(HBDDispatchResultOk());
        }
        return;
    }

    if (closeSelf) {
        if ([vc hbd_isCoveredInContainers]) {
            completion(HBDDispatchResultFail(HBDDispatchCodeCovered, @"Target scene is covered in its container."));
            return;
        }
        UINavigationController *popStack = [self popStackForCloseViewController:vc];
        if (popStack) {
            UIViewController *top = popStack.topViewController;
            BOOL oldHasLocalResult = top.hbd_hasLocalResult;
            NSInteger oldCode = top.hbd_resultCode;
            NSDictionary *oldData = top.hbd_resultData;
            BOOL appliedResult = [self applyCloseResult:result toViewController:top];
            [[HBDReactBridgeManager get] handleNavigationWithViewController:top action:@"pop" extras:@{} completion:^(NSDictionary *reply) {
                if ([popStack.viewControllers containsObject:top]) {
                    if (appliedResult) {
                        [top hbd_restoreLocalResult:oldHasLocalResult resultCode:oldCode resultData:oldData];
                    }
                    completion(reply && ![reply[@"ok"] boolValue] ? reply : HBDDispatchResultFail(HBDDispatchCodeNotReady, @"Target scene was not popped."));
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
    if (animated) {
        HBDViewController *targetPrimary = (target == host && [vc isKindOfClass:[HBDViewController class]])
            ? (HBDViewController *)vc
            : [[HBDReactBridgeManager get] primaryViewControllerInHierarchy:target];
        if (targetPrimary) {
            animated = targetPrimary.animatedTransition;
        }
    }

    BOOL oldHasLocalResult = target.hbd_hasLocalResult;
    NSInteger oldCode = target.hbd_resultCode;
    NSDictionary *oldData = target.hbd_resultData;
    BOOL appliedResult = [self applyCloseResult:result toViewController:target];
    if (!appliedResult && target == host && vc != target && !target.hbd_hasLocalResult && vc.hbd_hasLocalResult) {
        [target hbd_setLocalResultCode:vc.hbd_resultCode resultData:vc.hbd_resultData];
        appliedResult = YES;
    }

    [presenter dismissViewControllerAnimated:animated completion:^{
        if (target.presentingViewController != nil) {
            if (appliedResult) {
                [target hbd_restoreLocalResult:oldHasLocalResult resultCode:oldCode resultData:oldData];
            }
            completion(HBDDispatchResultFail(HBDDispatchCodeNotReady, @"Target scene was not dismissed."));
            return;
        }
        HBDViewController *revealed = [[HBDReactBridgeManager get] primaryViewControllerInHierarchy:presenter];
        if (revealed != nil) {
            [[HBDOrientationCoordinator shared] applyOrientationForViewController:revealed];
        }
        completion(HBDDispatchResultOk());
    }];
}

- (BOOL)applyCloseResult:(NSDictionary *)result toViewController:(UIViewController *)vc {
    if ([result[@"code"] isKindOfClass:NSNumber.class]) {
        NSDictionary *data = result[@"data"];
        [vc hbd_setLocalResultCode:[result[@"code"] integerValue] resultData:[data isKindOfClass:NSDictionary.class] ? data : nil];
        return YES;
    }
    return NO;
}

- (void)handleShowModalWithViewController:(UIViewController *)presenting extras:(NSDictionary *)extras completion:(HBDDispatchCompletion)completion {
    [self handleShowModalWithViewController:presenting extras:extras retryCount:0 completion:completion];
}

- (void)handleShowModalWithViewController:(UIViewController *)presenting extras:(NSDictionary *)extras retryCount:(NSUInteger)retryCount completion:(HBDDispatchCompletion)completion {
    if (![self preparePresentingViewController:presenting retryCount:retryCount retry:^(NSUInteger nextRetry) {
        [self handleShowModalWithViewController:presenting extras:extras retryCount:nextRetry completion:completion];
    } completion:completion]) {
        return;
    }

    UIViewController *vc = [self viewControllerWithExtras:extras];
    if (!vc) {
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Unable to create modal screen."));
        return;
    }
    NSInteger requestCode = [extras[@"requestCode"] isKindOfClass:[NSNumber class]] ? [extras[@"requestCode"] integerValue] : 0;
    vc.modalPresentationStyle = UIModalPresentationOverFullScreen;
    vc.modalTransitionStyle = UIModalTransitionStyleCrossDissolve;
    if ([vc isKindOfClass:[HBDViewController class]]) {
        [(HBDViewController *)vc syncModalStatusBarCapture];
    }
    [vc setHbd_requestCode:requestCode];
    [vc setHbd_presentingSceneId:presenting.hbd_sceneId];

    NSString *sceneId = [self resolvedSceneIdForViewController:vc];
    [presenting presentViewController:vc animated:NO completion:^{
        completion(HBDDispatchResultOkWithSceneId(sceneId));
    }];
}

- (UIViewController *)viewControllerWithExtras:(NSDictionary *)extras {
    NSString *moduleName = [extras[@"moduleName"] isKindOfClass:[NSString class]] ? extras[@"moduleName"] : nil;
    if (moduleName.length == 0) {
        return nil;
    }
    NSDictionary *props = [extras[@"props"] isKindOfClass:[NSDictionary class]] ? extras[@"props"] : nil;
    NSDictionary *options = [extras[@"options"] isKindOfClass:[NSDictionary class]] ? extras[@"options"] : nil;
    return [[HBDReactBridgeManager get] viewControllerWithModuleName:moduleName props:props options:options];
}

- (void)invalidate {
    //
}

@end
