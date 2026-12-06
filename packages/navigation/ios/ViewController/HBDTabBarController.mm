#import "HBDTabBarController.h"

#import "HBDFadeAnimation.h"
#import "HBDGlobalStyle.h"
#import "HBDReactBridgeManager.h"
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

- (NSArray *)tabKeys {
    NSMutableArray *keys = [NSMutableArray arrayWithCapacity:self.viewControllers.count];
    for (UIViewController *tab in self.viewControllers) {
        NSDictionary *item = [self tabViewController:tab].options[@"tabItem"];
        NSString *key = [item isKindOfClass:NSDictionary.class] ? item[@"key"] : nil;
        [keys addObject:([key isKindOfClass:NSString.class] && key.length) ? key : NSNull.null];
    }
    return keys;
}

- (void)setTabItem:(NSArray<NSDictionary *> *)options {
    if (![options isKindOfClass:[NSArray class]]) {
        return;
    }
    for (id rawOption in options) {
        if (![rawOption isKindOfClass:[NSDictionary class]]) {
            continue;
        }
        NSDictionary *option = (NSDictionary *)rawOption;
        NSUInteger index = NSNotFound;
        if ([option[@"index"] isKindOfClass:NSNumber.class]) {
            NSInteger signedIndex = [option[@"index"] integerValue];
            index = signedIndex >= 0 ? (NSUInteger)signedIndex : NSNotFound;
        } else if ([option[@"key"] isKindOfClass:NSString.class]) {
            index = [[self tabKeys] indexOfObject:option[@"key"]];
        }
        if (index == NSNotFound || index >= self.viewControllers.count) {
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
    if (![options isKindOfClass:[NSDictionary class]]) {
        return;
    }
    UITabBar *tabBar = self.tabBar;
    UITabBarAppearance *standardAppearance = [tabBar.standardAppearance copy] ?: [UITabBarAppearance new];
    UITabBarAppearance *scrollEdgeAppearance = [tabBar.scrollEdgeAppearance copy] ?: [standardAppearance copy];

    NSString *tabBarBackgroundColor = [options[@"tabBarBackgroundColor"] isKindOfClass:[NSString class]] ? options[@"tabBarBackgroundColor"] : nil;
    if (tabBarBackgroundColor) {
        UIColor *bgColor = [HBDUtils colorWithHexString:tabBarBackgroundColor];
        if (bgColor) {
            if (@available(iOS 26.0, *)) {
                //
            } else {
                UIImage *bgImage = [HBDUtils imageWithColor:bgColor];
                standardAppearance.backgroundImage = bgImage;
                scrollEdgeAppearance.backgroundImage = bgImage;
            }
        }
    }

    NSDictionary *tabBarShadowImage = [options[@"tabBarShadowImage"] isKindOfClass:[NSDictionary class]] ? options[@"tabBarShadowImage"] : nil;
    if (tabBarShadowImage) {
        UIImage *image = [UIImage new];
        NSDictionary *imageItem = [tabBarShadowImage[@"image"] isKindOfClass:[NSDictionary class]] ? tabBarShadowImage[@"image"] : nil;
        NSString *color = [tabBarShadowImage[@"color"] isKindOfClass:[NSString class]] ? tabBarShadowImage[@"color"] : nil;
        if (imageItem) {
            image = [HBDUtils UIImage:imageItem] ?: [UIImage new];
        } else if (color) {
            UIColor *parsed = [HBDUtils colorWithHexString:color];
            if (parsed) {
                image = [HBDUtils imageWithColor:parsed];
            }
        }
        standardAppearance.shadowImage = image;
        scrollEdgeAppearance.shadowImage = image;
        tabBar.shadowImage = image;
    }

    NSString *tabBarItemSelectedColor = [options[@"tabBarItemSelectedColor"] isKindOfClass:[NSString class]] ? options[@"tabBarItemSelectedColor"] : nil;
    NSString *tabBarItemNormalColor = [options[@"tabBarItemNormalColor"] isKindOfClass:[NSString class]] ? options[@"tabBarItemNormalColor"] : nil;

    if (tabBarItemSelectedColor || tabBarItemNormalColor) {
        UITabBarItemAppearance *existingItem = standardAppearance.stackedLayoutAppearance;
        HBDGlobalStyle *style = [self hbd_globalStyle];
        UIColor *parsedNormal = tabBarItemNormalColor ? [HBDUtils colorWithHexString:tabBarItemNormalColor] : nil;
        UIColor *parsedSelected = tabBarItemSelectedColor ? [HBDUtils colorWithHexString:tabBarItemSelectedColor] : nil;
        UIColor *normalColor = parsedNormal ?: existingItem.normal.iconColor ?: style.tabBarItemNormalColor;
        UIColor *selectedColor = parsedSelected ?: existingItem.selected.iconColor ?: style.tabBarItemSelectedColor;
        UITabBarItemAppearance *tabBarItem = [UITabBarItemAppearance new];
        tabBarItem.normal.titleTextAttributes = @{
            NSForegroundColorAttributeName: normalColor,
        };
        tabBarItem.normal.iconColor = normalColor;
        tabBarItem.selected.titleTextAttributes = @{
            NSForegroundColorAttributeName: selectedColor,
        };
        tabBarItem.selected.iconColor = selectedColor;
        standardAppearance.stackedLayoutAppearance = tabBarItem;
        standardAppearance.inlineLayoutAppearance = tabBarItem;
        standardAppearance.compactInlineLayoutAppearance = tabBarItem;
        scrollEdgeAppearance.stackedLayoutAppearance = tabBarItem;
        scrollEdgeAppearance.inlineLayoutAppearance = tabBarItem;
        scrollEdgeAppearance.compactInlineLayoutAppearance = tabBarItem;
    }

    tabBar.standardAppearance = standardAppearance;
    tabBar.scrollEdgeAppearance = scrollEdgeAppearance;

    for (UIViewController *tab in self.viewControllers) {
        HBDViewController *hbdvc = [self tabViewController:tab];
        [hbdvc applyTabBarOptions:hbdvc.options];
    }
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
