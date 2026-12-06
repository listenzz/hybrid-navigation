#import "HBDStackNavigator.h"

#import "HBDNavigationController.h"
#import "HBDReactBridgeManager.h"
#import "UINavigationController+HBD.h"

#import <React/RCTLog.h>

@implementation HBDStackNavigator

- (NSString *)name {
    return @"stack";
}

- (NSArray<NSString *> *)supportActions {
    return @[@"push", @"pop", @"popTo", @"popToRoot", @"redirectTo"];
}

- (BOOL)handlesViewController:(UIViewController *)vc {
    return [self isMemberOfClass:[HBDStackNavigator class]] && [vc isKindOfClass:[HBDNavigationController class]];
}

- (UIViewController *)viewControllerWithLayout:(NSDictionary *)layout {
    NSDictionary *model = [layout[self.name] isKindOfClass:[NSDictionary class]] ? layout[self.name] : nil;
    if (!model) {
        return nil;
    }

    NSArray *children = model[@"children"];
    if (![children isKindOfClass:[NSArray class]] || children.count == 0) {
        return nil;
    }
    NSDictionary *firstChild = [children.firstObject isKindOfClass:[NSDictionary class]] ? children.firstObject : nil;
    if (!firstChild) {
        return nil;
    }
    UIViewController *vc = [[HBDReactBridgeManager get] viewControllerWithLayout:firstChild];
    if (!vc) {
        return nil;
    }
    return [[HBDNavigationController alloc] initWithRootViewController:vc];
}

- (NSDictionary *)routeGraphWithViewController:(UIViewController *)vc {
    if (![vc isKindOfClass:[HBDNavigationController class]]) {
        return nil;
    }

    HBDNavigationController *nav = (HBDNavigationController *)vc;

    NSMutableArray *children = [[NSMutableArray alloc] init];
    for (NSUInteger i = 0; i < nav.childViewControllers.count; i++) {
        UIViewController *child = nav.childViewControllers[i];
        NSDictionary *graph = [[HBDReactBridgeManager get] routeGraphWithViewController:child];
        if (graph) {
            [children addObject:graph];
        }
    }

    return @{
        @"layout": self.name,
        @"sceneId": nav.hbd_sceneId,
        @"children": children,
        @"mode": [nav hbd_mode],
    };
}

- (HBDViewController *)primaryViewControllerWithViewController:(UIViewController *)vc {
    if (![vc isKindOfClass:[UINavigationController class]]) {
        return nil;
    }
    UINavigationController *nav = (UINavigationController *)vc;
    return [[HBDReactBridgeManager get] primaryViewControllerInHierarchy:nav.topViewController];
}

- (void)handleNavigationWithViewController:(UIViewController *)vc action:(NSString *)action extras:(NSDictionary *)extras completion:(HBDDispatchCompletion)completion {
    UINavigationController *nav = [self navigationControllerForViewController:vc];
    if (!nav) {
        RCTLogInfo(@"[Navigation] 找不到对应的 UINavigationController from:%@", extras[@"from"]);
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Target scene is not inside a navigation stack."));
        return;
    }

    if (nav.transitionCoordinator) {
        RCTLogInfo(@"[Navigation] 等待上个 action 执行完成 from:%@ %@ to:%@", extras[@"from"], action, extras[@"to"]);
        HBDReactBridgeManager *manager = [HBDReactBridgeManager get];
        [manager waitForTransitionOnViewController:nav
                                         commandId:manager.activeCommandId
                                        retryCount:0
                                            action:^{
            [self handleNavigationWithViewController:vc action:action extras:extras completion:completion];
        } onTimeout:nil];
        return;
    }

    if ([action isEqualToString:@"push"]) {
        [self handlePushWithNavigationController:nav caller:vc extras:extras completion:completion];
        return;
    }

    if ([action isEqualToString:@"pop"]) {
        [self handlePopWithNavigationController:nav viewController:vc completion:completion];
        return;
    }

    if ([action isEqualToString:@"popTo"]) {
        [self handlePopToWithNavigationController:nav extras:extras completion:completion];
        return;
    }

    if ([action isEqualToString:@"popToRoot"]) {
        [self handlePopToRootWithNavigationController:nav extras:extras completion:completion];
        return;
    }

    if ([action isEqualToString:@"redirectTo"]) {
        [self handleRedirectToWithNavigationController:nav target:vc extras:extras completion:completion];
        return;
    }

    completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, [NSString stringWithFormat:@"Unsupported stack action: %@", action]));
}

- (BOOL)isCallerCoveredInNavigationController:(UINavigationController *)nav caller:(UIViewController *)caller {
    return caller != nil && ([caller hbd_isCoveredByPresentation] || [caller hbd_isCoveredInContainers]);
}

- (nullable NSDictionary *)removalPlanWithViewController:(UIViewController *)vc action:(NSString *)action extras:(NSDictionary *)extras {
    UINavigationController *nav = [self navigationControllerForViewController:vc];
    if (!nav) {
        return HBDRemovalPlan(HBDDispatchCodeInvalidAction, @[], nil, nil);
    }
    NSArray<UIViewController *> *children = nav.viewControllers;
    if ([action isEqualToString:@"pop"]) {
        if ([self isCallerCoveredInNavigationController:nav caller:vc]) {
            return HBDRemovalPlan(HBDDispatchCodeCovered, @[], nil, nil);
        }
        if (children.count <= 1) {
            return HBDRemovalPlan(HBDDispatchCodeInvalidAction, @[], nil, nil);
        }
        return HBDRemovalPlan(HBDDispatchCodeOk, [children.lastObject hbd_collectLeafSceneIds], @"pop", nil);
    }
    if ([action isEqualToString:@"popTo"]) {
        UIViewController *target = [self findViewControllerWithNavigationController:nav extras:extras];
        if (!target) {
            return HBDRemovalPlan(HBDDispatchCodeSceneNotFound, @[], nil, nil);
        }
        NSUInteger targetIndex = [children indexOfObject:target];
        if (targetIndex == NSNotFound || targetIndex + 1 >= children.count) {
            return HBDRemovalPlan(@"noop", @[], nil, nil);
        }
        NSMutableArray<NSString *> *sceneIds = [NSMutableArray array];
        for (NSInteger i = (NSInteger)children.count - 1; i > (NSInteger)targetIndex; i--) {
            [sceneIds addObjectsFromArray:[children[(NSUInteger)i] hbd_collectLeafSceneIds]];
        }
        return HBDRemovalPlan(HBDDispatchCodeOk, sceneIds, @"popTo", nil);
    }
    if ([action isEqualToString:@"popToRoot"]) {
        if (children.count <= 1) {
            return HBDRemovalPlan(@"noop", @[], nil, nil);
        }
        NSMutableArray<NSString *> *sceneIds = [NSMutableArray array];
        for (NSInteger i = (NSInteger)children.count - 1; i > 0; i--) {
            [sceneIds addObjectsFromArray:[children[(NSUInteger)i] hbd_collectLeafSceneIds]];
        }
        return HBDRemovalPlan(HBDDispatchCodeOk, sceneIds, @"popToRoot", nil);
    }
    if ([action isEqualToString:@"redirectTo"]) {
        NSUInteger targetIndex = [children indexOfObject:vc];
        if (targetIndex == NSNotFound) {
            return HBDRemovalPlan(@"noop", @[], nil, nil);
        }
        NSMutableArray<NSString *> *sceneIds = [NSMutableArray array];
        for (NSInteger i = (NSInteger)children.count - 1; i >= (NSInteger)targetIndex; i--) {
            [sceneIds addObjectsFromArray:[children[(NSUInteger)i] hbd_collectLeafSceneIds]];
        }
        return HBDRemovalPlan(HBDDispatchCodeOk, sceneIds, @"redirectTo", nil);
    }
    return HBDRemovalPlan(@"noop", @[], nil, nil);
}

- (void)handlePushWithNavigationController:(UINavigationController *)nav
                                    caller:(UIViewController *)caller
                                    extras:(NSDictionary *)extras
                                completion:(HBDDispatchCompletion)completion {
    if ([self isCallerCoveredInNavigationController:nav caller:caller]) {
        completion(HBDDispatchResultFail(HBDDispatchCodeCovered, @"Target scene is covered in its stack."));
        return;
    }

    UIViewController *vc = [self viewControllerWithExtras:extras];
    if (!vc) {
        RCTLogInfo(@"[Navigation] 无法创建对应的页面 %@", extras[@"moduleName"]);
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Unable to create target screen for push."));
        return;
    }
    NSInteger requestCode = [extras[@"requestCode"] isKindOfClass:[NSNumber class]] ? [extras[@"requestCode"] integerValue] : 0;
    if (requestCode != 0) {
        [vc setHbd_requestCode:requestCode];
        if (caller && caller != nav && caller != nav.topViewController && caller.hbd_sceneId.length > 0) {
            [vc setHbd_pushCallerSceneId:caller.hbd_sceneId];
        }
    }

    BOOL animated = YES;
    if ([vc isKindOfClass:[HBDViewController class]]) {
        HBDViewController *hbdvc = (HBDViewController *)vc;
        animated = hbdvc.animatedTransition || hbdvc.screenOrientation == HBDScreenOrientationLandscape;
    }

    NSString *sceneId = vc.hbd_sceneId;
    if (animated) {
        [nav pushViewController:vc animated:YES];
        [self animateAlongsideTransition:nav result:HBDDispatchResultOkWithSceneId(sceneId) completion:completion];
    } else {
        [nav pushViewController:vc animated:NO];
        completion(HBDDispatchResultOkWithSceneId(sceneId));
    }
}

- (void)handlePopWithNavigationController:(UINavigationController *)nav viewController:(UIViewController *)vc completion:(HBDDispatchCompletion)completion {
    if ([self isCallerCoveredInNavigationController:nav caller:vc]) {
        completion(HBDDispatchResultFail(HBDDispatchCodeCovered, @"Target scene is covered."));
        return;
    }
    if (nav.viewControllers.count <= 1) {
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Cannot pop the root scene of a stack."));
        return;
    }
    UIViewController *top = nav.topViewController ?: vc;
    BOOL animated = YES;
    if ([top isKindOfClass:[HBDViewController class]]) {
        HBDViewController *hbdvc = (HBDViewController *)top;
        animated = hbdvc.animatedTransition || hbdvc.screenOrientation == HBDScreenOrientationLandscape;
    }

    if (animated) {
        [nav popViewControllerAnimated:YES];
        [self animateAlongsideTransition:nav completion:completion];
    } else {
        [nav popViewControllerAnimated:NO];
        completion(HBDDispatchResultOk());
    }
}

- (void)handlePopToWithNavigationController:(UINavigationController *)nav extras:(NSDictionary *)extras completion:(HBDDispatchCompletion)completion {
    NSString *moduleName = [extras[@"moduleName"] isKindOfClass:[NSString class]] ? extras[@"moduleName"] : nil;
    if (moduleName.length == 0) {
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Target moduleName or sceneId is required for popTo."));
        return;
    }
    UIViewController *vc = [self findViewControllerWithNavigationController:nav extras:extras];
    if (!vc) {
        RCTLogInfo(@"[Navigation] 找不到要 popTo 的页面 %@", moduleName);
        completion(HBDDispatchResultFail(HBDDispatchCodeSceneNotFound, [NSString stringWithFormat:@"Can't find target scene to popTo: %@", moduleName]));
        return;
    }

    UIViewController *from_vc = [self findFromViewControllerWithNavigationController:nav extras:extras];

    BOOL animated = YES;
    if ([from_vc isKindOfClass:[HBDViewController class]]) {
        HBDViewController *hbdvc = (HBDViewController *)from_vc;
        animated = hbdvc.animatedTransition || hbdvc.screenOrientation == HBDScreenOrientationLandscape;
    }

    if (animated) {
        [nav popToViewController:vc animated:YES];
        [self animateAlongsideTransition:nav completion:completion];
    } else {
        [nav popToViewController:vc animated:NO];
        completion(HBDDispatchResultOk());
    }
}

- (UIViewController *)findFromViewControllerWithNavigationController:(UINavigationController *)nav extras:(NSDictionary *)extras {
    NSArray *children = nav.childViewControllers;
    NSString *moduleName = [extras[@"from"] isKindOfClass:[NSString class]] ? extras[@"from"] : nil;
    if (moduleName.length == 0) {
        return nav.topViewController;
    }

    for (NSUInteger i = children.count; i > 0; i--) {
        NSUInteger index = i - 1;
        UIViewController *vc = children[index];
        NSString *vcModuleName = [vc isKindOfClass:[HBDViewController class]] ? ((HBDViewController *)vc).moduleName : nil;
        if ([moduleName isEqualToString:vcModuleName] || [moduleName isEqualToString:vc.hbd_sceneId]) {
            return vc;
        }
    }

    return nav.topViewController;
}

- (UIViewController *)findViewControllerWithNavigationController:(UINavigationController *)nav extras:(NSDictionary *)extras {
    NSArray *children = nav.childViewControllers;
    NSString *moduleName = [extras[@"moduleName"] isKindOfClass:[NSString class]] ? extras[@"moduleName"] : nil;
    if (moduleName.length == 0) {
        return nil;
    }
    BOOL inclusive = [extras[@"inclusive"] isKindOfClass:[NSNumber class]] && [extras[@"inclusive"] boolValue];

    for (NSUInteger i = children.count; i > 0; i--) {
        NSUInteger index = i - 1;
        UIViewController *vc = children[index];
        NSString *vcModuleName = [vc isKindOfClass:[HBDViewController class]] ? ((HBDViewController *)vc).moduleName : nil;
        if ([moduleName isEqualToString:vcModuleName] || [moduleName isEqualToString:vc.hbd_sceneId]) {
            if (inclusive && index > 0) {
                return children[index - 1];
            }
            return vc;
        }
    }

    return nil;
}

- (void)handlePopToRootWithNavigationController:(UINavigationController *)nav extras:(NSDictionary *)extras completion:(HBDDispatchCompletion)completion {
    UIViewController *from_vc = [self findFromViewControllerWithNavigationController:nav extras:extras];

    BOOL animated = YES;
    if ([from_vc isKindOfClass:[HBDViewController class]]) {
        HBDViewController *hbdvc = (HBDViewController *)from_vc;
        animated = hbdvc.animatedTransition || hbdvc.screenOrientation == HBDScreenOrientationLandscape;
    }

    if (animated) {
        [nav popToRootViewControllerAnimated:YES];
        [self animateAlongsideTransition:nav completion:completion];
    } else {
        [nav popToRootViewControllerAnimated:NO];
        completion(HBDDispatchResultOk());
    }
}

- (void)handleRedirectToWithNavigationController:(UINavigationController *)nav target:(UIViewController *)target extras:(NSDictionary *)extras completion:(HBDDispatchCompletion)completion {
    if (nav.viewControllers.count == 0) {
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Navigation stack is empty."));
        return;
    }
    UIViewController *vc = [self viewControllerWithExtras:extras];
    if (!vc) {
        RCTLogInfo(@"[Navigation] 无法创建对应的页面 %@", extras[@"moduleName"]);
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Unable to create target screen for redirectTo."));
        return;
    }
    BOOL targetInStack = target != nil && [nav.viewControllers containsObject:target];
    if (targetInStack) {
        if (vc.hbd_requestCode == 0 && target.hbd_requestCode != 0) {
            [vc setHbd_requestCode:target.hbd_requestCode];
        }
        if (vc.hbd_pushCallerSceneId.length == 0 && target.hbd_pushCallerSceneId.length > 0) {
            [vc setHbd_pushCallerSceneId:target.hbd_pushCallerSceneId];
        }
        [target setHbd_requestCode:0];
        [target setHbd_pushCallerSceneId:nil];
    }

    BOOL animated = YES;
    if ([vc isKindOfClass:[HBDViewController class]]) {
        HBDViewController *hbdvc = (HBDViewController *)vc;
        animated = hbdvc.animatedTransition || hbdvc.screenOrientation == HBDScreenOrientationLandscape;
    }

    NSString *sceneId = vc.hbd_sceneId;
    if (animated) {
        if (![nav hbd_redirectToViewController:vc target:target animated:YES]) {
            completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Unable to redirectTo on navigation stack."));
            return;
        }
        [self animateAlongsideTransition:nav result:HBDDispatchResultOkWithSceneId(sceneId) completion:completion];
    } else {
        if (![nav hbd_redirectToViewController:vc target:target animated:NO]) {
            completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Unable to redirectTo on navigation stack."));
            return;
        }
        completion(HBDDispatchResultOkWithSceneId(sceneId));
    }
}

- (void)animateAlongsideTransition:(UINavigationController *)nav completion:(HBDDispatchCompletion)completion {
    [self animateAlongsideTransition:nav result:HBDDispatchResultOk() completion:completion];
}

- (void)animateAlongsideTransition:(UINavigationController *)nav result:(NSDictionary *)result completion:(HBDDispatchCompletion)completion {
    if (!nav.transitionCoordinator) {
        completion(result);
        return;
    }

    [nav.transitionCoordinator animateAlongsideTransition:^(id<UIViewControllerTransitionCoordinatorContext> _Nonnull context) {
        // empty
    } completion:^(id<UIViewControllerTransitionCoordinatorContext> _Nonnull context) {
        completion(result);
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

- (UINavigationController *)navigationControllerForViewController:(UIViewController *)vc {
    if ([vc isKindOfClass:[UINavigationController class]]) {
        return (UINavigationController *)vc;
    }

    if (vc.navigationController) {
        return vc.navigationController;
    }

    return [self navigationControllerFromDrawerIfExist:vc];
}

- (nullable UINavigationController *)navigationControllerFromDrawerIfExist:(UIViewController *)vc {
    HBDDrawerController *drawer = [vc hbd_drawerController];
    if (!drawer) {
        return nil;
    }

    UIViewController *content = drawer.contentController;
    if ([content isKindOfClass:[UITabBarController class]]) {
        UIViewController *selected = ((UITabBarController *)content).selectedViewController;
        if ([selected isKindOfClass:[UINavigationController class]]) {
            return (UINavigationController *)selected;
        }
        return selected.navigationController;
    }

    if ([content isKindOfClass:[UINavigationController class]]) {
        return (UINavigationController *)content;
    }
    return content.navigationController;
}

- (void)invalidate {
    //
}

@end
