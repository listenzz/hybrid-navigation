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

- (UIViewController *)viewControllerWithLayout:(NSDictionary *)layout {
    NSDictionary *model = layout[self.name];
    NSArray *children = model[@"children"];
    if (!children) {
        return nil;
    }
   
    NSMutableArray *viewControllers = [[NSMutableArray alloc] initWithCapacity:4];
    for (NSDictionary *tab in children) {
        UIViewController *vc = [[HBDReactBridgeManager get] viewControllerWithLayout:tab];
        if (vc) {
            [viewControllers addObject:vc];
        }
    }
    if (viewControllers.count == 0) {
        return nil;
    }
    
    NSDictionary *options = model[@"options"];
    HBDTabBarController *tabBarController = [[HBDTabBarController alloc] init];
    [tabBarController setViewControllers:viewControllers];

    if (options) {
        NSNumber *selectedIndex = options[@"selectedIndex"];
        if (selectedIndex) {
            tabBarController.selectedIndex = (NSUInteger) [selectedIndex integerValue];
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
    for (NSUInteger i = 0; i < tabBarController.childViewControllers.count; i++) {
        UIViewController *child = tabBarController.childViewControllers[i];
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
    return [[HBDReactBridgeManager get] primaryViewControllerWithViewController:tabBarController.selectedViewController];
}

- (UITabBarController *)tabBarControllerForViewController:(UIViewController *)vc {
    if ([vc isKindOfClass:[UITabBarController class]]) {
        return (UITabBarController *) vc;
    } else {
        return vc.tabBarController;
    }
}

- (void)handleSwitchTabWithTabBarController:(UITabBarController *)tabBarController extras:(NSDictionary *)extras completion:(HBDDispatchCompletion)completion {
    BOOL popToRoot = [extras[@"popToRoot"] boolValue];
    NSNumber *toNumber = extras[@"to"];
    NSString *key = extras[@"tabKey"];
    if ([key isKindOfClass:NSString.class]) {
        NSUInteger index = NSNotFound;
        if ([tabBarController isKindOfClass:HBDTabBarController.class]) {
            index = [[(HBDTabBarController *)tabBarController tabKeys] indexOfObject:key];
        }
        if (index == NSNotFound) {
            completion(HBDDispatchResultFail(HBDDispatchCodeSceneNotFound, @"Tab key was not found."));
            return;
        }
        toNumber = @(index);
    }
    if (![toNumber isKindOfClass:[NSNumber class]]) {
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Tab index is required for switchTab."));
        return;
    }
    NSInteger toIndex = [toNumber integerValue];
    if (toIndex < 0 || (NSUInteger)toIndex >= tabBarController.viewControllers.count) {
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, [NSString stringWithFormat:@"Tab index out of bounds: %ld", (long)toIndex]));
        return;
    }
    NSUInteger to = (NSUInteger)toIndex;

    if (tabBarController.selectedIndex == to) {
        completion(HBDDispatchResultOk());
        return;
    }
    
    if (popToRoot) {
        UIViewController *selectedViewController = [tabBarController selectedViewController];
        UINavigationController *nav = nil;
        if ([selectedViewController isKindOfClass:[UINavigationController class]]) {
            nav = (UINavigationController *)selectedViewController;
        } else {
            nav = selectedViewController.navigationController;
        }
        
        if (nav && nav.childViewControllers.count > 1) {
            [nav popToRootViewControllerAnimated:NO];
        }
    }
    
    tabBarController.selectedIndex = to;
    
    completion(HBDDispatchResultOk());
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
