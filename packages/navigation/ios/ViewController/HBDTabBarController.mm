#import "HBDTabBarController.h"

#import "HBDFadeAnimation.h"
#import "HBDGlobalStyle.h"
#import "HBDReactViewController.h"
#import "HBDUtils.h"
#import "UIViewController+HBD.h"

#import <React/RCTLog.h>

@interface HBDTabBarController () <UITabBarControllerDelegate>

@end

@implementation HBDTabBarController

- (UIViewController *)childViewControllerForStatusBarHidden {
    return self.selectedViewController;
}

- (UIViewController *)childViewControllerForStatusBarStyle {
    return self.selectedViewController;
}

- (UIViewController *)childViewControllerForHomeIndicatorAutoHidden {
    return self.selectedViewController;
}

- (void)viewDidLoad {
    [super viewDidLoad];
    self.definesPresentationContext = NO;
    self.delegate = self;
    [self applyGlobalStyle:[self hbd_globalStyle]];
}

- (void)applyGlobalStyle:(HBDGlobalStyle *)style {
    if (!style) {
        return;
    }
    [style applyToTabBar:self.tabBar];
    for (UIViewController *tab in self.viewControllers) {
        HBDViewController *hbdvc = [self tabViewController:tab];
        [hbdvc applyTabBarOptions:hbdvc.options];
    }
}

- (void)setTabItem:(NSArray<NSDictionary *> *)options {
    for (NSDictionary *option in options) {
        NSUInteger index = (NSUInteger)(option[@"index"] ? [option[@"index"] integerValue] : 0);
        if (index >= self.viewControllers.count) {
            continue;
        }
        UIViewController *tab = self.viewControllers[index];
        HBDViewController *hbdvc = [self tabViewController:tab];
        [hbdvc updateTabBarItem:option];
    }
}

- (HBDViewController *)tabViewController:(UIViewController *)vc {
    if ([vc isKindOfClass:[UINavigationController class]]) {
        UINavigationController *nav = (UINavigationController *)vc;
        return [self tabViewController:[nav.viewControllers firstObject]];
    } else if ([vc isKindOfClass:[HBDViewController class]]) {
        return (HBDViewController *)vc;
    }

    return nil;
}

- (void)updateTabBar:(NSDictionary *)options {
    UITabBar *tabBar = self.tabBar;
    NSString *tabBarBackgroundColor = options[@"tabBarBackgroundColor"];
    if (tabBarBackgroundColor) {
        if (@available(iOS 26.0, *)) {
            //
        } else {
            [tabBar standardAppearance].backgroundImage = [HBDUtils imageWithColor:[HBDUtils colorWithHexString:tabBarBackgroundColor]];
            [tabBar scrollEdgeAppearance].backgroundImage = [HBDUtils imageWithColor:[HBDUtils colorWithHexString:tabBarBackgroundColor]];
        }
    }

    NSDictionary *tabBarShadowImage = options[@"tabBarShadowImage"];
    if (RCTNilIfNull(tabBarShadowImage)) {
        UIImage *image = [UIImage new];
        NSDictionary *imageItem = tabBarShadowImage[@"image"];
        NSString *color = tabBarShadowImage[@"color"];
        if (imageItem) {
            image = [HBDUtils UIImage:imageItem];
        } else if (color) {
            image = [HBDUtils imageWithColor:[HBDUtils colorWithHexString:color]];
        }
        tabBar.shadowImage = image;
    }

    NSString *tabBarItemSelectedColor = options[@"tabBarItemSelectedColor"];
    NSString *tabBarItemNormalColor = options[@"tabBarItemNormalColor"];

    if (tabBarItemSelectedColor) {
        if (!tabBarItemNormalColor) {
            tabBarItemNormalColor = @"#666666";
        }
        UITabBarItemAppearance *tabBarItem = [UITabBarItemAppearance new];
        tabBarItem.normal.titleTextAttributes = @{
            NSForegroundColorAttributeName: [HBDUtils colorWithHexString:tabBarItemNormalColor],
        };
        tabBarItem.normal.iconColor = [HBDUtils colorWithHexString:tabBarItemNormalColor];
        tabBarItem.selected.titleTextAttributes = @{
            NSForegroundColorAttributeName: [HBDUtils colorWithHexString:tabBarItemSelectedColor],
        };
        tabBarItem.selected.iconColor = [HBDUtils colorWithHexString:tabBarItemSelectedColor];
        tabBar.standardAppearance.stackedLayoutAppearance = tabBarItem;
        tabBar.scrollEdgeAppearance.stackedLayoutAppearance = tabBarItem;
    }

    for (UIViewController *tab in self.childViewControllers) {
        HBDViewController *hbdvc = [self tabViewController:tab];
        [hbdvc applyTabBarOptions:hbdvc.options];
    }
}

- (void)hbd_didReceiveResultCode:(NSInteger)resultCode resultData:(NSDictionary *)data requestCode:(NSInteger)requestCode {
    [super hbd_didReceiveResultCode:resultCode resultData:data requestCode:requestCode];
}

- (void)setSelectedIndex:(NSUInteger)selectedIndex {
    if (selectedIndex < self.viewControllers.count) {
        [self setSelectedViewController:self.viewControllers[selectedIndex]];
    }
}

- (BOOL)tabBarController:(UITabBarController *)tabBarController shouldSelectViewController:(UIViewController *)viewController {
    return YES;
}

- (id<UIViewControllerAnimatedTransitioning>)tabBarController:(UITabBarController *)tabBarController animationControllerForTransitionFromViewController:(UIViewController *)fromVC toViewController:(UIViewController *)toVC {
    if (toVC.viewLoaded) {
        return nil;
    }

    return [[HBDFadeAnimation alloc] init];
}

@end
