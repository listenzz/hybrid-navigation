#import "HBDDrawerNavigator.h"

#import "HBDReactBridgeManager.h"

@implementation HBDDrawerNavigator

- (NSString *)name {
    return @"drawer";
}

- (NSArray<NSString *> *)supportActions {
    return @[@"toggleMenu", @"openMenu", @"closeMenu", @"setMenuInteractive"];
}

- (UIViewController *)viewControllerWithLayout:(NSDictionary *)layout {
    NSDictionary *model = layout[self.name];
    if (!model) {
        return nil;
    }
    
    NSArray *children = model[@"children"];
    if (children.count < 2) {
        return nil;
    }
    
    UIViewController *content = [[HBDReactBridgeManager get] viewControllerWithLayout:children[0]];
    UIViewController *menu = [[HBDReactBridgeManager get] viewControllerWithLayout:children[1]];
    
    if (!content || !menu) {
        return nil;
    }

    HBDDrawerController *drawer = [[HBDDrawerController alloc] initWithContentViewController:content menuViewController:menu];
    NSDictionary *options = model[@"options"];

    if (options) {
        NSNumber *maxDrawerWidth = options[@"maxDrawerWidth"];
        if (maxDrawerWidth) {
            [drawer setMaxDrawerWidth:[maxDrawerWidth floatValue]];
        }

        NSNumber *minDrawerMargin = options[@"minDrawerMargin"];
        if (minDrawerMargin) {
            [drawer setMinDrawerMargin:[minDrawerMargin floatValue]];
        }

        NSNumber *menuInteractive = options[@"menuInteractive"];
        if (menuInteractive) {
            drawer.menuInteractive = [menuInteractive boolValue];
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
        @"layout": @"drawer",
        @"sceneId": drawer.hbd_sceneId,
        @"children": children,
        @"mode": [drawer hbd_mode],
    };
}

- (HBDViewController *)primaryViewControllerWithViewController:(UIViewController *)vc {
    if (![vc isKindOfClass:[HBDDrawerController class]]) {
        return nil;
    }
    
    HBDDrawerController *drawer = (HBDDrawerController *)vc;
    if (drawer.isMenuOpened) {
        return [[HBDReactBridgeManager get] primaryViewControllerWithViewController:drawer.menuController];
    } else {
        return [[HBDReactBridgeManager get] primaryViewControllerWithViewController:drawer.contentController];
    }
}

- (void)handleNavigationWithViewController:(UIViewController *)vc action:(NSString *)action extras:(NSDictionary *)extras completion:(HBDDispatchCompletion)completion {
    HBDDrawerController *drawer = [vc hbd_drawerController];
    if (!drawer) {
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Target scene is not inside a drawer."));
        return;
    }

    if ([action isEqualToString:@"toggleMenu"]) {
        [drawer toggleMenu];
        completion(HBDDispatchResultOk());
        return;
    }
    
    if ([action isEqualToString:@"openMenu"]) {
        [drawer openMenu];
        completion(HBDDispatchResultOk());
        return;
    }
    
    if ([action isEqualToString:@"closeMenu"]) {
        [drawer closeMenu];
        completion(HBDDispatchResultOk());
        return;
    }

    if ([action isEqualToString:@"setMenuInteractive"]) {
        drawer.menuInteractive = [extras[@"enabled"] boolValue];
        completion(HBDDispatchResultOk());
        return;
    }

    completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, [NSString stringWithFormat:@"Unsupported drawer action: %@", action]));
}

- (void)invalidate {
    // 
}

@end
