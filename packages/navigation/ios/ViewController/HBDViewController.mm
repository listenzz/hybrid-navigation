#import "HBDViewController.h"

#import "HBDGlobalStyle.h"
#import "HBDNativeEvent.h"
#import "HBDOrientationCoordinator.h"
#import "HBDReactBridgeManager.h"
#import "HBDUtils.h"
#import "UIImage+WithBadge.h"

#import <React/RCTLog.h>

static void HBDEmitSceneStateChange(NSString *sceneId, HBDSceneLifecycleState prevState, HBDSceneLifecycleState newState) {
    if (sceneId.length == 0) {
        return;
    }
    NSDictionary *payload = @{
        @"sceneId": sceneId,
        @"state": HBDSceneLifecycleStateToString(newState),
        @"prevState": HBDSceneLifecycleStateToString(prevState),
    };
    dispatch_block_t emitBlock = ^{
        HBDNativeEvent *event = [HBDNativeEvent getInstance];
        if (event) {
            [event emitOnSceneStateChange:payload];
        }
    };
    if ([NSThread isMainThread]) {
        emitBlock();
    } else {
        dispatch_async(dispatch_get_main_queue(), emitBlock);
    }
}

@interface HBDViewController ()

@property(nonatomic, copy, readwrite) NSDictionary *props;
@property(nonatomic, copy, readwrite) NSDictionary *options;
@property(nonatomic, assign, readwrite) BOOL animatedTransition;
@property(nonatomic, strong, readwrite) HBDSceneLifecycleStateMachine *lifecycleStateMachine;

@end

@implementation HBDViewController

- (void)dealloc {
    HBDSceneLifecycleState prevState = self.lifecycleStateMachine.state;
    if (prevState != HBDSceneLifecycleStateDestroyed) {
        NSString *sceneId = self.hbd_sceneId;
        if (prevState == HBDSceneLifecycleStateVisible) {
            HBDEmitSceneStateChange(sceneId, HBDSceneLifecycleStateVisible, HBDSceneLifecycleStateInvisible);
            prevState = HBDSceneLifecycleStateInvisible;
        }
        HBDEmitSceneStateChange(sceneId, prevState, HBDSceneLifecycleStateDestroyed);
        [self.lifecycleStateMachine markDestroyed];
    }
}

- (instancetype)initWithNibName:(NSString *)nibNameOrNil bundle:(NSBundle *)nibBundleOrNil {
    return [self initWithModuleName:nil props:nil options:nil];
}

- (instancetype)initWithCoder:(NSCoder *)aDecoder {
    return [self initWithModuleName:nil props:nil options:nil];
}

- (instancetype)initWithModuleName:(NSString *)moduleName props:(NSDictionary *)props options:(NSDictionary *)options {
    if (self = [super initWithNibName:nil bundle:nil]) {
        _moduleName = moduleName;
        _options = options ? [options copy] : @{};
        _props = props ? [props copy] : @{};
        _animatedTransition = YES;
        _lifecycleStateMachine = [[HBDSceneLifecycleStateMachine alloc] init];
        __weak HBDViewController *weakSelf = self;
        _lifecycleStateMachine.onStateChange = ^(HBDSceneLifecycleState prevState, HBDSceneLifecycleState newState) {
            HBDViewController *strongSelf = weakSelf;
            if (strongSelf) {
                [strongSelf sceneLifecycleDidChangeFromState:prevState toState:newState];
            }
        };

        if (_options[@"animatedTransition"]) {
            _animatedTransition = [_options[@"animatedTransition"] boolValue];
        }

        [self applyOptions:_options];
        [self applyTabBarOptions:_options];
    }
    return self;
}

- (HBDScreenOrientation)screenOrientation {
    return HBDScreenOrientationFromString(self.options[@"orientation"]);
}

- (BOOL)isNativeManagedLifecycle {
    return YES;
}

- (void)sceneLifecycleDidChangeFromState:(HBDSceneLifecycleState)prevState toState:(HBDSceneLifecycleState)newState {
    if ([HBDReactBridgeManager get].isReactModuleRegisterCompleted || newState == HBDSceneLifecycleStateDestroyed) {
        HBDEmitSceneStateChange(self.hbd_sceneId, prevState, newState);
    }
}

- (void)setAppProperties:(NSDictionary *)props {
    self.props = props;
}

- (UIStatusBarStyle)preferredStatusBarStyle {
    return self.hbd_barStyle == UIBarStyleDefault ? UIStatusBarStyleDarkContent : UIStatusBarStyleLightContent;
}

- (BOOL)prefersStatusBarHidden {
    return [self hbd_statusBarHidden];
}

- (BOOL)prefersHomeIndicatorAutoHidden {
    if (self.options[@"homeIndicatorAutoHiddenIOS"]) {
        return [self.options[@"homeIndicatorAutoHiddenIOS"] boolValue];
    }
    return NO;
}

- (void)viewWillAppear:(BOOL)animated {
    [super viewWillAppear:animated];
    BOOL interactive = self.transitionCoordinator.interactive || self.navigationController.transitionCoordinator.interactive;
    if (!interactive) {
        [[HBDOrientationCoordinator shared] applyOrientationForViewController:self];
    }
    [self.lifecycleStateMachine viewWillAppearWithInteractiveTransition:interactive];
}

- (void)viewDidAppear:(BOOL)animated {
    [super viewDidAppear:animated];
    [[HBDOrientationCoordinator shared] applyOrientationForViewController:self];
    [self.lifecycleStateMachine viewDidAppear];
}

- (void)viewWillDisappear:(BOOL)animated {
    [super viewWillDisappear:animated];
    BOOL interactive = self.transitionCoordinator.interactive || self.navigationController.transitionCoordinator.interactive;
    [self.lifecycleStateMachine viewWillDisappearWithInteractiveTransition:interactive];
}

- (void)viewDidDisappear:(BOOL)animated {
    [super viewDidDisappear:animated];
    [self.lifecycleStateMachine viewDidDisappear];
}

- (void)viewDidLayoutSubviews {
    [super viewDidLayoutSubviews];
    [self.lifecycleStateMachine viewDidLayoutSubviews];
}

- (void)viewDidLoad {
    [super viewDidLoad];
    [self setScreenBackgroundColor];
    if ([self isNativeManagedLifecycle]) {
        [self.lifecycleStateMachine markMounted];
        [self.lifecycleStateMachine markFirstRenderComplete];
    }
}

- (void)setScreenBackgroundColor {
    if (self.modalPresentationStyle == UIModalPresentationOverFullScreen) {
        [self setModalBackgroundColor];
        return;
    }

    NSString *screenColor = self.options[@"screenBackgroundColor"];
    if (screenColor) {
        self.view.backgroundColor = [HBDUtils colorWithHexString:screenColor];
    } else {
        self.view.backgroundColor = [self hbd_globalStyle].screenBackgroundColor;
    }
}

- (void)setModalBackgroundColor {
    self.view.backgroundColor = UIColor.clearColor;

    NSString *screenColor = self.options[@"screenBackgroundColor"];

    if (!screenColor) {
        return;
    }

    UIColor *color = [HBDUtils colorWithHexString:screenColor];
    if (colorHasAlphaComponent(color)) {
        self.view.backgroundColor = color;
    }
}

- (void)applyTabBarOptions:(NSDictionary *)options {
    NSDictionary *tabItem = options[@"tabItem"];
    if ([tabItem isKindOfClass:[NSDictionary class]]) {
        UITabBarItem *tabBarItem = self.tabBarItem;
        tabBarItem.title = tabItem[@"title"];

        NSDictionary *badge = tabItem[@"badge"];
        tabBarItem.badgeValue = [self badgeText:badge];
        HBDGlobalStyle *style = [self hbd_globalStyle];
        tabBarItem.badgeColor = style.tabBarBadgeColor;

        NSDictionary *unselectedIcon = tabItem[@"unselectedIcon"];
        NSDictionary *icon = tabItem[@"icon"];
        UITabBar *tabBar = self.tabBarController.tabBar;
        BOOL dot = [self showDotBadge:badge];

        UITabBarItemAppearance *itemAppearance = tabBar.standardAppearance.stackedLayoutAppearance;
        UIColor *normalIconColor = itemAppearance.normal.iconColor ?: style.tabBarItemNormalColor;
        UIColor *selectedIconColor = itemAppearance.selected.iconColor ?: style.tabBarItemSelectedColor;
        if (unselectedIcon) {
            tabBarItem.image = [[HBDUtils UIImage:unselectedIcon] hbd_withIconColor:nil badgeColor:dot ? tabBarItem.badgeColor : UIColor.clearColor];
            tabBarItem.selectedImage = [[HBDUtils UIImage:icon] hbd_withIconColor:nil badgeColor:dot ? tabBarItem.badgeColor : UIColor.clearColor];
        } else {
            tabBarItem.image = [[HBDUtils UIImage:icon] hbd_withIconColor:normalIconColor badgeColor:dot ? tabBarItem.badgeColor : UIColor.clearColor];
            tabBarItem.selectedImage = [[HBDUtils UIImage:icon] hbd_withIconColor:selectedIconColor badgeColor:dot ? tabBarItem.badgeColor : UIColor.clearColor];
        }
        self.tabBarItem = tabBarItem;
    }
}

- (void)updateTabBarItem:(NSDictionary *)option {
    if (![option isKindOfClass:[NSDictionary class]]) {
        return;
    }
    NSMutableDictionary *mutableOptions = self.options ? [self.options mutableCopy] : [NSMutableDictionary dictionary];
    NSDictionary *existingTabItem = [mutableOptions[@"tabItem"] isKindOfClass:[NSDictionary class]] ? mutableOptions[@"tabItem"] : @{};
    NSMutableDictionary *mutableTabItem = [existingTabItem mutableCopy];

    NSString *title = option[@"title"];
    if (title != nil) {
        mutableTabItem[@"title"] = title;
    }

    NSDictionary *badge = option[@"badge"];
    if (badge != nil) {
        mutableTabItem[@"badge"] = badge;
    }

    NSDictionary *icon = option[@"icon"];
    if ([icon isKindOfClass:[NSDictionary class]]) {
        if (icon[@"selected"] != nil) {
            mutableTabItem[@"icon"] = icon[@"selected"];
        }
        if (icon[@"unselected"] != nil) {
            mutableTabItem[@"unselectedIcon"] = icon[@"unselected"];
        } else {
            [mutableTabItem removeObjectForKey:@"unselectedIcon"];
        }
    }

    mutableOptions[@"tabItem"] = [mutableTabItem copy];
    self.options = [mutableOptions copy];
    [self applyTabBarOptions:self.options];
}

- (BOOL)showDotBadge:(NSDictionary *)badge {
    if (badge) {
        BOOL hidden = badge[@"hidden"] ? [badge[@"hidden"] boolValue] : YES;
        return hidden ? NO : (badge[@"dot"] ? [badge[@"dot"] boolValue] : NO);
    }
    return NO;
}

- (NSString *)badgeText:(NSDictionary *)badge {
    if (badge) {
        BOOL hidden = badge[@"hidden"] ? [badge[@"hidden"] boolValue] : YES;
        return hidden ? nil : (badge[@"text"] ? badge[@"text"] : nil);
    }
    return nil;
}

- (void)applyOptions:(NSDictionary *)options {
    NSString *statusBarStyle = options[@"statusBarStyle"];
    if (statusBarStyle) {
        if ([statusBarStyle isEqualToString:@"dark-content"]) {
            self.hbd_barStyle = UIBarStyleDefault;
        } else {
            self.hbd_barStyle = UIBarStyleBlack;
        }
    }

    // Native TopBar has been removed and UINavigationBar stays hidden.
    self.extendedLayoutIncludesOpaqueBars = YES;

    NSNumber *statusBarHidden = options[@"statusBarHidden"];
    if (statusBarHidden) {
        self.hbd_statusBarHidden = [statusBarHidden boolValue];
    }

    NSNumber *backInteractive = options[@"backInteractive"];
    if (backInteractive) {
        self.hbd_backInteractive = [backInteractive boolValue];
    }
}

- (void)updateOptions:(NSDictionary *)options {
    self.options = [HBDUtils mergeItem:options withTarget:self.options ?: @{}];

    NSMutableDictionary *target = [options mutableCopy];
    [self applyOptions:target];

    NSString *screenColor = options[@"screenBackgroundColor"];
    if (screenColor && [self isViewLoaded]) {
        self.view.backgroundColor = [HBDUtils colorWithHexString:screenColor];
    }

    if (options[@"statusBarHidden"] || options[@"statusBarStyle"]) {
        [self setNeedsStatusBarAppearanceUpdate];
    }

    if (options[@"homeIndicatorAutoHiddenIOS"]) {
        [self setNeedsUpdateOfHomeIndicatorAutoHidden];
    }

    if (options[@"orientation"]) {
        [[HBDOrientationCoordinator shared] sceneOptionsDidUpdate:self];
    }
}

@end
