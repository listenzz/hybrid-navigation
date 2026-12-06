#import "HBDDrawerNavigator.h"

#import "HBDReactBridgeManager.h"

@implementation HBDDrawerNavigator

- (NSString *)name {
    return @"drawer";
}

- (NSArray<NSString *> *)supportActions {
    return @[@"toggleMenu", @"openMenu", @"closeMenu", @"setMenuInteractive"];
}

- (BOOL)handlesViewController:(UIViewController *)vc {
    return [self isMemberOfClass:[HBDDrawerNavigator class]] && [vc isKindOfClass:[HBDDrawerController class]];
}

- (UIViewController *)viewControllerWithLayout:(NSDictionary *)layout {
    NSDictionary *model = [layout[self.name] isKindOfClass:[NSDictionary class]] ? layout[self.name] : nil;
    if (!model) {
        return nil;
    }

    NSArray *children = [model[@"children"] isKindOfClass:[NSArray class]] ? model[@"children"] : nil;
    if (children.count < 2 || ![children[0] isKindOfClass:[NSDictionary class]] || ![children[1] isKindOfClass:[NSDictionary class]]) {
        return nil;
    }

    UIViewController *content = [[HBDReactBridgeManager get] viewControllerWithLayout:children[0]];
    UIViewController *menu = [[HBDReactBridgeManager get] viewControllerWithLayout:children[1]];

    if (!content || !menu) {
        return nil;
    }

    HBDDrawerController *drawer = [[HBDDrawerController alloc] initWithContentViewController:content menuViewController:menu];
    NSDictionary *options = [model[@"options"] isKindOfClass:[NSDictionary class]] ? model[@"options"] : nil;

    if (options) {
        if ([options[@"maxDrawerWidth"] isKindOfClass:[NSNumber class]]) {
            [drawer setMaxDrawerWidth:[options[@"maxDrawerWidth"] floatValue]];
        }

        if ([options[@"minDrawerMargin"] isKindOfClass:[NSNumber class]]) {
            [drawer setMinDrawerMargin:[options[@"minDrawerMargin"] floatValue]];
        }

        if ([options[@"menuInteractive"] isKindOfClass:[NSNumber class]]) {
            drawer.menuInteractive = [options[@"menuInteractive"] boolValue];
        }
    }

    return drawer;
}

- (NSDictionary *)routeGraphWithViewController:(UIViewController *)vc {
    if (![vc isKindOfClass:[HBDDrawerController class]]) {
        return nil;
    }
    
    HBDDrawerController *drawer = (HBDDrawerController *) vc;
    NSMutableArray *children = [[NSMutableArray alloc] initWithCapacity:2];
    NSDictionary *content = [[HBDReactBridgeManager get] routeGraphWithViewController:drawer.contentController];
    if (content) {
        [children addObject:content];
    }
    NSDictionary *menu = [[HBDReactBridgeManager get] routeGraphWithViewController:drawer.menuController];
    if (menu) {
        [children addObject:menu];
    }
    return @{
        @"layout": self.name,
        @"sceneId": drawer.hbd_sceneId,
        @"children": children,
        @"mode": [drawer hbd_mode],
        @"menuOpened": @(drawer.isMenuOpened),
    };
}

- (HBDViewController *)primaryViewControllerWithViewController:(UIViewController *)vc {
    if (![vc isKindOfClass:[HBDDrawerController class]]) {
        return nil;
    }
    
    HBDDrawerController *drawer = (HBDDrawerController *)vc;
    if (drawer.isMenuOpened) {
        return [[HBDReactBridgeManager get] primaryViewControllerInHierarchy:drawer.menuController];
    } else {
        return [[HBDReactBridgeManager get] primaryViewControllerInHierarchy:drawer.contentController];
    }
}

- (void)handleNavigationWithViewController:(UIViewController *)vc action:(NSString *)action extras:(NSDictionary *)extras completion:(HBDDispatchCompletion)completion {
    HBDDrawerController *drawer = [vc hbd_drawerController];
    if (!drawer) {
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Target scene is not inside a drawer."));
        return;
    }

    if ([action isEqualToString:@"toggleMenu"]) {
        [drawer toggleMenuWithCompletion:^{
            completion(HBDDispatchResultOk());
        }];
        return;
    }
    
    if ([action isEqualToString:@"openMenu"]) {
        [drawer openMenuWithCompletion:^{
            completion(HBDDispatchResultOk());
        }];
        return;
    }
    
    if ([action isEqualToString:@"closeMenu"]) {
        [drawer closeMenuWithCompletion:^{
            completion(HBDDispatchResultOk());
        }];
        return;
    }

    if ([action isEqualToString:@"setMenuInteractive"]) {
        drawer.menuInteractive = [extras[@"enabled"] isKindOfClass:[NSNumber class]] && [extras[@"enabled"] boolValue];
        completion(HBDDispatchResultOk());
        return;
    }

    completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, [NSString stringWithFormat:@"Unsupported drawer action: %@", action]));
}

- (void)invalidate {
    // 
}

@end
