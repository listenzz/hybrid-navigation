#import "HBDTabNavigator.h"

#import "HBDTabBarController.h"
#import "HBDReactBridgeManager.h"
#import "HBDUtils.h"
#import "HBDGlobalStyle.h"

#import <React/RCTUtils.h>

@implementation HBDTabNavigator

- (NSString *)name {
    return @"tabs";
}

- (NSArray<NSString *> *)supportActions {
    return @[@"switchTab"];
}

- (BOOL)handlesViewController:(UIViewController *)vc {
    return [self isMemberOfClass:[HBDTabNavigator class]] && [vc isKindOfClass:[HBDTabBarController class]];
}

- (UIViewController *)viewControllerWithLayout:(NSDictionary *)layout {
    NSDictionary *model = [layout[self.name] isKindOfClass:[NSDictionary class]] ? layout[self.name] : nil;
    NSArray *children = [model[@"children"] isKindOfClass:[NSArray class]] ? model[@"children"] : nil;
    if (!children) {
        return nil;
    }

    NSMutableArray *viewControllers = [[NSMutableArray alloc] initWithCapacity:4];
    for (id tab in children) {
        if (![tab isKindOfClass:[NSDictionary class]]) {
            continue;
        }
        UIViewController *vc = [[HBDReactBridgeManager get] viewControllerWithLayout:(NSDictionary *)tab];
        if (vc) {
            [viewControllers addObject:vc];
        }
    }
    if (viewControllers.count == 0) {
        return nil;
    }

    NSDictionary *options = [model[@"options"] isKindOfClass:[NSDictionary class]] ? model[@"options"] : nil;
    HBDTabBarController *tabBarController = [[HBDTabBarController alloc] init];
    [tabBarController setViewControllers:viewControllers];

    if (options && [options[@"selectedIndex"] isKindOfClass:[NSNumber class]]) {
        NSInteger selectedIndex = [options[@"selectedIndex"] integerValue];
        if (selectedIndex >= 0 && (NSUInteger)selectedIndex < viewControllers.count) {
            tabBarController.selectedIndex = (NSUInteger)selectedIndex;
        }
    }

    return tabBarController;
}

- (NSDictionary *)routeGraphWithViewController:(UIViewController *)vc {
    if (![vc isKindOfClass:[HBDTabBarController class]]) {
        return nil;
    }

    HBDTabBarController *tabBarController = (HBDTabBarController *) vc;
    NSMutableArray *children = [[NSMutableArray alloc] init];
    for (UIViewController *child in tabBarController.viewControllers) {
        NSDictionary *graph = [[HBDReactBridgeManager get] routeGraphWithViewController:child];
        if (graph) {
            [children addObject:graph];
        }
    }
    
    return @{
        @"layout": self.name,
        @"sceneId": tabBarController.hbd_sceneId,
        @"children": children,
        @"mode": [tabBarController hbd_mode],
        @"tabKeys": [tabBarController tabKeys],
        @"selectedIndex": @(tabBarController.selectedIndex)
    };
}

- (HBDViewController *)primaryViewControllerWithViewController:(UIViewController *)vc {
    if (![vc isKindOfClass:[UITabBarController class]]) {
        return nil;
    }
    UITabBarController *tabBarController = (UITabBarController *) vc;
    return [[HBDReactBridgeManager get] primaryViewControllerInHierarchy:tabBarController.selectedViewController];
}

- (UITabBarController *)tabBarControllerForViewController:(UIViewController *)vc {
    if ([vc isKindOfClass:[UITabBarController class]]) {
        return (UITabBarController *) vc;
    } else {
        return vc.tabBarController;
    }
}

- (NSInteger)resolveTargetTabIndexForTabBarController:(UITabBarController *)tabBarController extras:(NSDictionary *)extras {
    id toValue = extras[@"to"];
    if ([toValue isKindOfClass:[NSString class]]) {
        if ([tabBarController isKindOfClass:[HBDTabBarController class]]) {
            NSUInteger found = [[(HBDTabBarController *)tabBarController tabKeys] indexOfObject:(NSString *)toValue];
            if (found != NSNotFound) {
                return (NSInteger)found;
            }
        }
        return NSNotFound;
    }
    if ([toValue isKindOfClass:[NSNumber class]]) {
        return [(NSNumber *)toValue integerValue];
    }
    return NSNotFound;
}

- (nullable NSDictionary *)removalPlanWithViewController:(UIViewController *)vc action:(NSString *)action extras:(NSDictionary *)extras {
    if (![action isEqualToString:@"switchTab"]) {
        return HBDRemovalPlan(@"noop", @[], nil, nil);
    }
    BOOL popToRoot = [extras[@"popToRoot"] isKindOfClass:[NSNumber class]] && [extras[@"popToRoot"] boolValue];
    if (!popToRoot) {
        return HBDRemovalPlan(@"noop", @[], nil, nil);
    }
    UITabBarController *tabBarController = [self tabBarControllerForViewController:vc];
    if (!tabBarController) {
        return HBDRemovalPlan(@"noop", @[], nil, nil);
    }
    NSInteger toIndex = [self resolveTargetTabIndexForTabBarController:tabBarController extras:extras];
    if (toIndex == NSNotFound || toIndex < 0 || (NSUInteger)toIndex >= tabBarController.viewControllers.count || (NSUInteger)toIndex == tabBarController.selectedIndex) {
        return HBDRemovalPlan(@"noop", @[], nil, nil);
    }
    UIViewController *previousTab = tabBarController.selectedViewController;
    if (![previousTab isKindOfClass:[UINavigationController class]]) {
        return HBDRemovalPlan(@"noop", @[], nil, nil);
    }
    NSArray<UIViewController *> *children = ((UINavigationController *)previousTab).viewControllers;
    if (children.count <= 1) {
        return HBDRemovalPlan(@"noop", @[], nil, nil);
    }
    NSMutableArray<NSString *> *sceneIds = [NSMutableArray array];
    for (NSInteger i = (NSInteger)children.count - 1; i > 0; i--) {
        [sceneIds addObjectsFromArray:[children[(NSUInteger)i] hbd_collectLeafSceneIds]];
    }
    return HBDRemovalPlan(HBDDispatchCodeOk, sceneIds, @"popToRoot", nil);
}

- (void)handleSwitchTabWithTabBarController:(UITabBarController *)tabBarController extras:(NSDictionary *)extras completion:(HBDDispatchCompletion)completion {
    BOOL popToRoot = [extras[@"popToRoot"] isKindOfClass:[NSNumber class]] && [extras[@"popToRoot"] boolValue];
    id toValue = extras[@"to"];
    if (![toValue isKindOfClass:[NSString class]] && ![toValue isKindOfClass:[NSNumber class]]) {
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Tab index or key is required for switchTab."));
        return;
    }
    NSInteger toIndex = [self resolveTargetTabIndexForTabBarController:tabBarController extras:extras];
    if (toIndex == NSNotFound) {
        completion(HBDDispatchResultFail(HBDDispatchCodeSceneNotFound, [NSString stringWithFormat:@"Can't find tab for key: %@", toValue]));
        return;
    }
    if (toIndex < 0 || (NSUInteger)toIndex >= tabBarController.viewControllers.count) {
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, [NSString stringWithFormat:@"Tab index out of bounds: %ld", (long)toIndex]));
        return;
    }
    NSUInteger to = (NSUInteger)toIndex;

    if (tabBarController.selectedIndex == to) {
        completion(HBDDispatchResultOk());
        return;
    }
    
    UIViewController *previousTab = popToRoot ? [tabBarController selectedViewController] : nil;
    tabBarController.selectedIndex = to;

    dispatch_block_t finalizeSwitchTab = ^{
        if ([previousTab isKindOfClass:[UINavigationController class]] &&
            tabBarController.selectedViewController != previousTab) {
            UINavigationController *nav = (UINavigationController *)previousTab;
            if (nav.viewControllers.count > 1) {
                [nav popToRootViewControllerAnimated:NO];
            }
        }
        completion(HBDDispatchResultOk());
    };

    if (tabBarController.transitionCoordinator) {
        HBDReactBridgeManager *manager = [HBDReactBridgeManager get];
        [manager waitForTransitionOnViewController:tabBarController
                                         commandId:manager.activeCommandId
                                        retryCount:0
                                            action:finalizeSwitchTab
                                         onTimeout:finalizeSwitchTab];
    } else {
        finalizeSwitchTab();
    }
}

- (void)handleNavigationWithViewController:(UIViewController *)vc action:(NSString *)action extras:(NSDictionary *)extras completion:(HBDDispatchCompletion)completion {
    UITabBarController *tabBarController = [self tabBarControllerForViewController:vc];

    if (!tabBarController) {
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Target scene is not inside a tab bar."));
        return;
    }

    if ([action isEqualToString:@"switchTab"]) {
        [self handleSwitchTabWithTabBarController:tabBarController extras:extras completion:completion];
        return;
    }

    completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, [NSString stringWithFormat:@"Unsupported tab action: %@", action]));
}

- (void)invalidate {
    //
}

@end
