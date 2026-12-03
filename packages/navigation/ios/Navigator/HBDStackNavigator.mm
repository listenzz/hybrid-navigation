#import "HBDStackNavigator.h"

#import "HBDGlobalStyle.h"
#import "HBDNavigationController.h"
#import "HBDReactBridgeManager.h"
#import "HBDReactViewController.h"
#import "UINavigationController+HBD.h"

#import <React/RCTLog.h>

static const NSTimeInterval HBDPushPrewarmTimeoutSeconds = 0.18;

@implementation HBDStackNavigator

- (NSString *)name {
    return @"stack";
}

- (NSArray<NSString *> *)supportActions {
    return @[@"push", @"pushLayout", @"pop", @"popTo", @"popToRoot", @"redirectTo"];
}

- (UIViewController *)viewControllerWithLayout:(NSDictionary *)layout {
    NSDictionary *model = layout[self.name];
    if (!model) {
        return nil;
    }

    NSArray *children = model[@"children"];
    if (![children isKindOfClass:[NSArray class]] || children.count == 0) {
        return nil;
    }
    UIViewController *vc = [[HBDReactBridgeManager get] viewControllerWithLayout:children.firstObject];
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
        @"layout": @"stack",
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
    return [[HBDReactBridgeManager get] primaryViewControllerWithViewController:nav.topViewController];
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
        NSUInteger commandId = manager.activeCommandId;
        [nav.transitionCoordinator animateAlongsideTransition:^(id<UIViewControllerTransitionCoordinatorContext> _Nonnull context) {
            // empty
        } completion:^(id<UIViewControllerTransitionCoordinatorContext> _Nonnull context) {
            dispatch_async(dispatch_get_main_queue(), ^{
                if (commandId != 0 && manager.activeCommandId != commandId) {
                    return;
                }
                [self handleNavigationWithViewController:vc action:action extras:extras completion:completion];
            });
        }];
        return;
    }

    if ([action isEqualToString:@"push"]) {
        [self handlePushWithNavigationController:nav extras:extras completion:completion];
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

    if ([action isEqualToString:@"pushLayout"]) {
        [self handlePushLayoutWithNavigationController:nav extras:extras completion:completion];
        return;
    }

    completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, [NSString stringWithFormat:@"Unsupported stack action: %@", action]));
}

- (void)handlePushWithNavigationController:(UINavigationController *)nav extras:(NSDictionary *)extras completion:(HBDDispatchCompletion)completion {
    UIViewController *vc = [self viewControllerWithExtras:extras];
    if (!vc) {
        RCTLogInfo(@"[Navigation] 无法创建对应的页面 %@", extras[@"moduleName"]);
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Unable to create target screen for push."));
        return;
    }
    NSInteger requestCode = [extras[@"requestCode"] integerValue];
    if (requestCode != 0) {
        [vc setHbd_requestCode:requestCode];
    }

    BOOL animated = YES;
    if ([vc isKindOfClass:[HBDViewController class]]) {
        HBDViewController *hbdvc = (HBDViewController *)vc;
        animated = hbdvc.animatedTransition || hbdvc.screenOrientation == HBDScreenOrientationLandscape;
    }

    NSString *sceneId = vc.hbd_sceneId;
    if (animated) {
        BOOL canPrewarm = [HBDReactBridgeManager get].globalStyle.prewarmPush &&
            [vc isKindOfClass:[HBDReactViewController class]] &&
            nav.tabBarController == nil &&
            nav.presentingViewController == nil &&
            nav.view.window != nil &&
            CGSizeEqualToSize(nav.view.bounds.size, nav.view.window.bounds.size);
        if (canPrewarm) {
            HBDReactViewController *reactVC = (HBDReactViewController *)vc;
            HBDReactBridgeManager *manager = [HBDReactBridgeManager get];
            NSUInteger commandId = manager.activeCommandId;
            __weak HBDStackNavigator *weakSelf = self;
            __weak UINavigationController *weakNav = nav;
            BOOL prewarming = [reactVC prepareForAnimatedPushInView:nav.view
                                                                timeout:HBDPushPrewarmTimeoutSeconds
                                                             completion:^{
                HBDStackNavigator *strongSelf = weakSelf;
                UINavigationController *strongNav = weakNav;
                if (commandId != 0 && manager.activeCommandId != commandId) {
                    return;
                }
                if (!strongSelf || !strongNav || !strongNav.view.window || vc.navigationController != nil) {
                    completion(HBDDispatchResultFail(HBDDispatchCodeHostUnavailable, @"Navigation stack is unavailable after push prewarm."));
                    return;
                }
                [strongNav pushViewController:vc animated:YES];
                [strongSelf animateAlongsideTransition:strongNav result:HBDDispatchResultOkWithSceneId(sceneId) completion:completion];
            }];
            if (prewarming) {
                return;
            }
        }
        [nav pushViewController:vc animated:YES];
        [self animateAlongsideTransition:nav result:HBDDispatchResultOkWithSceneId(sceneId) completion:completion];
    } else {
        [nav pushViewController:vc animated:NO];
        completion(HBDDispatchResultOkWithSceneId(sceneId));
    }
}

- (void)handlePopWithNavigationController:(UINavigationController *)nav viewController:(UIViewController *)vc completion:(HBDDispatchCompletion)completion {
    BOOL animated = YES;
    if ([vc isKindOfClass:[HBDViewController class]]) {
        HBDViewController *hbdvc = (HBDViewController *)vc;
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
    UIViewController *vc = [self findViewControllerWithNavigationController:nav extras:extras];
    if (!vc) {
        RCTLogInfo(@"[Navigation] 找不到要 popTo 的页面 %@", extras[@"moduleName"]);
        completion(HBDDispatchResultFail(HBDDispatchCodeSceneNotFound, [NSString stringWithFormat:@"Can't find target scene to popTo: %@", extras[@"moduleName"]]));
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
    NSString *moduleName = extras[@"from"];
    BOOL inclusive = [extras[@"inclusive"] boolValue];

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

- (UIViewController *)findViewControllerWithNavigationController:(UINavigationController *)nav extras:(NSDictionary *)extras {
    NSArray *children = nav.childViewControllers;
    NSString *moduleName = extras[@"moduleName"];
    BOOL inclusive = [extras[@"inclusive"] boolValue];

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
    UIViewController *vc = [self viewControllerWithExtras:extras];
    if (!vc) {
        RCTLogInfo(@"[Navigation] 无法创建对应的页面 %@", extras[@"moduleName"]);
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Unable to create target screen for redirectTo."));
        return;
    }
    if (vc.hbd_requestCode == 0 && target.hbd_requestCode != 0) {
        [vc setHbd_requestCode:target.hbd_requestCode];
    }

    BOOL animated = YES;
    if ([vc isKindOfClass:[HBDViewController class]]) {
        HBDViewController *hbdvc = (HBDViewController *)vc;
        animated = hbdvc.animatedTransition || hbdvc.screenOrientation == HBDScreenOrientationLandscape;
    }

    NSString *sceneId = vc.hbd_sceneId;
    if (animated) {
        [nav hbd_redirectToViewController:vc target:target animated:YES];
        [self animateAlongsideTransition:nav result:HBDDispatchResultOkWithSceneId(sceneId) completion:completion];
    } else {
        [nav hbd_redirectToViewController:vc target:target animated:NO];
        completion(HBDDispatchResultOkWithSceneId(sceneId));
    }
}

- (void)handlePushLayoutWithNavigationController:(UINavigationController *)nav extras:(NSDictionary *)extras completion:(HBDDispatchCompletion)completion {
    NSDictionary *layout = extras[@"layout"];
    UIViewController *vc = [[HBDReactBridgeManager get] viewControllerWithLayout:layout];
    if (!vc) {
        RCTLogInfo(@"[Navigation] 无法创建对应的 vc");
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Unable to create layout for pushLayout."));
        return;
    }
    NSInteger requestCode = [extras[@"requestCode"] integerValue];
    if (requestCode != 0) {
        [vc setHbd_requestCode:requestCode];
    }
    HBDViewController *primary = [[HBDReactBridgeManager get] primaryViewControllerWithViewController:vc];
    NSString *sceneId = primary.hbd_sceneId.length > 0 ? primary.hbd_sceneId : vc.hbd_sceneId;

    [nav pushViewController:vc animated:YES];
    [self animateAlongsideTransition:nav result:HBDDispatchResultOkWithSceneId(sceneId) completion:completion];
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
    NSString *moduleName = extras[@"moduleName"];
    NSDictionary *props = extras[@"props"];
    NSDictionary *options = extras[@"options"];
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
