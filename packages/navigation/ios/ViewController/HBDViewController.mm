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
@property(nonatomic, assign) BOOL pendingVisibleEmission;

@end

@implementation HBDViewController

- (void)dealloc {
    HBDSceneLifecycleState prevState = self.lifecycleStateMachine.state;
    if (prevState != HBDSceneLifecycleStateDestroyed) {
        NSString *sceneId = self.hbd_existingSceneId;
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
        _lifecycleStateMachine.readyForVisibleCheck = ^BOOL(BOOL flushLayout) {
            HBDViewController *controller = weakSelf;
            return controller != nil && ![controller hbd_isCoveredByOverContextModal];
        };

        id animatedTransition = _options[@"animatedTransition"];
        if ([animatedTransition isKindOfClass:[NSNumber class]]) {
            _animatedTransition = [animatedTransition boolValue];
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
        self.pendingVisibleEmission = NO;
        HBDEmitSceneStateChange(self.hbd_sceneId, prevState, newState);
    } else {
        self.pendingVisibleEmission = (newState == HBDSceneLifecycleStateVisible);
    }
}

- (void)syncPendingVisibleEmissionIfNeeded {
    if (self.pendingVisibleEmission &&
        self.lifecycleStateMachine.state == HBDSceneLifecycleStateVisible &&
        [HBDReactBridgeManager get].isReactModuleRegisterCompleted) {
        self.pendingVisibleEmission = NO;
        HBDEmitSceneStateChange(self.hbd_sceneId, HBDSceneLifecycleStateCreated, HBDSceneLifecycleStateVisible);
    }
}

- (void)markSceneDestroyed {
    [self.lifecycleStateMachine markDestroyed];
}

- (void)setAppProperties:(NSDictionary *)props {
    self.props = props;
}

- (BOOL)hasExplicitStatusBarOptions {
    return [self.options[@"statusBarStyle"] isKindOfClass:[NSString class]] ||
        [self.options[@"statusBarHidden"] isKindOfClass:[NSNumber class]];
}

- (void)syncModalStatusBarCapture {
    if (self.modalPresentationStyle == UIModalPresentationOverFullScreen ||
        self.modalPresentationStyle == UIModalPresentationOverCurrentContext) {
        self.modalPresentationCapturesStatusBarAppearance = [self hasExplicitStatusBarOptions];
    }
}

- (UIStatusBarStyle)preferredStatusBarStyle {
    if (self.modalPresentationCapturesStatusBarAppearance &&
        ![self.options[@"statusBarStyle"] isKindOfClass:[NSString class]] &&
        self.presentingViewController != nil) {
        HBDViewController *presenter = [[HBDReactBridgeManager get] primaryViewControllerInHierarchy:self.presentingViewController];
        if (presenter && presenter != self) {
            return [presenter preferredStatusBarStyle];
        }
    }
    return self.hbd_barStyle == UIBarStyleDefault ? UIStatusBarStyleDarkContent : UIStatusBarStyleLightContent;
}

- (BOOL)prefersStatusBarHidden {
    if (self.modalPresentationCapturesStatusBarAppearance &&
        ![self.options[@"statusBarHidden"] isKindOfClass:[NSNumber class]] &&
        self.presentingViewController != nil) {
        HBDViewController *presenter = [[HBDReactBridgeManager get] primaryViewControllerInHierarchy:self.presentingViewController];
        if (presenter && presenter != self) {
            return [presenter prefersStatusBarHidden];
        }
    }
    return [self hbd_statusBarHidden];
}

- (BOOL)prefersHomeIndicatorAutoHidden {
    id value = self.options[@"homeIndicatorAutoHiddenIOS"];
    if ([value isKindOfClass:[NSNumber class]]) {
        return [value boolValue];
    }
    return NO;
}

- (void)viewWillAppear:(BOOL)animated {
    [super viewWillAppear:animated];
    BOOL interactive = self.transitionCoordinator.interactive || self.navigationController.transitionCoordinator.interactive;
    if (!interactive && self.lifecycleStateMachine.state != HBDSceneLifecycleStateDestroyed) {
        [[HBDOrientationCoordinator shared] applyOrientationForViewController:self];
    }
    [self.lifecycleStateMachine viewWillAppearWithInteractiveTransition:interactive];
}

- (void)viewDidAppear:(BOOL)animated {
    [super viewDidAppear:animated];
    if (self.lifecycleStateMachine.state != HBDSceneLifecycleStateDestroyed) {
        [[HBDOrientationCoordinator shared] applyOrientationForViewController:self];
    }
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
        [[HBDReactBridgeManager get] markViewHierarchyReadyIfManagedNativeRootExists];
    }
}

- (void)setScreenBackgroundColor {
    if ([[self hbd_mode] isEqualToString:@"modal"]) {
        [self setModalBackgroundColor];
        return;
    }

    NSString *screenColor = [self.options[@"screenBackgroundColor"] isKindOfClass:[NSString class]] ? self.options[@"screenBackgroundColor"] : nil;
    UIColor *parsed = screenColor ? [HBDUtils colorWithHexString:screenColor] : nil;
    self.view.backgroundColor = parsed ?: [self hbd_globalStyle].screenBackgroundColor;
}

- (void)setModalBackgroundColor {
    self.view.backgroundColor = UIColor.clearColor;

    NSString *screenColor = [self.options[@"screenBackgroundColor"] isKindOfClass:[NSString class]] ? self.options[@"screenBackgroundColor"] : nil;
    if (!screenColor) {
        return;
    }

    UIColor *color = [HBDUtils colorWithHexString:screenColor];
    if (color && colorHasAlphaComponent(color)) {
        self.view.backgroundColor = color;
    }
}

- (void)applyTabBarOptions:(NSDictionary *)options {
    NSDictionary *tabItem = [options isKindOfClass:[NSDictionary class]] ? options[@"tabItem"] : nil;
    if ([tabItem isKindOfClass:[NSDictionary class]]) {
        UITabBarItem *tabBarItem = self.tabBarItem;
        id title = tabItem[@"title"];
        tabBarItem.title = [title isKindOfClass:[NSString class]] ? title : nil;

        NSDictionary *badge = [tabItem[@"badge"] isKindOfClass:[NSDictionary class]] ? tabItem[@"badge"] : nil;
        tabBarItem.badgeValue = [self badgeText:badge];
        HBDGlobalStyle *style = [self hbd_globalStyle];
        tabBarItem.badgeColor = style.tabBarBadgeColor;

        NSDictionary *unselectedIcon = [tabItem[@"unselectedIcon"] isKindOfClass:[NSDictionary class]] ? tabItem[@"unselectedIcon"] : nil;
        NSDictionary *icon = [tabItem[@"icon"] isKindOfClass:[NSDictionary class]] ? tabItem[@"icon"] : nil;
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
    if ([badge isKindOfClass:[NSDictionary class]]) {
        BOOL hidden = [badge[@"hidden"] isKindOfClass:[NSNumber class]] ? [badge[@"hidden"] boolValue] : YES;
        return hidden ? NO : ([badge[@"dot"] isKindOfClass:[NSNumber class]] ? [badge[@"dot"] boolValue] : NO);
    }
    return NO;
}

- (NSString *)badgeText:(NSDictionary *)badge {
    if ([badge isKindOfClass:[NSDictionary class]]) {
        BOOL hidden = [badge[@"hidden"] isKindOfClass:[NSNumber class]] ? [badge[@"hidden"] boolValue] : YES;
        return hidden ? nil : ([badge[@"text"] isKindOfClass:[NSString class]] ? badge[@"text"] : nil);
    }
    return nil;
}

- (void)applyOptions:(NSDictionary *)options {
    if (![options isKindOfClass:[NSDictionary class]]) {
        return;
    }
    id statusBarStyle = options[@"statusBarStyle"];
    if ([statusBarStyle isKindOfClass:[NSString class]]) {
        if ([statusBarStyle isEqualToString:@"dark-content"]) {
            self.hbd_barStyle = UIBarStyleDefault;
        } else {
            self.hbd_barStyle = UIBarStyleBlack;
        }
    }

    // Native TopBar has been removed and UINavigationBar stays hidden.
    self.extendedLayoutIncludesOpaqueBars = YES;

    id statusBarHidden = options[@"statusBarHidden"];
    if ([statusBarHidden isKindOfClass:[NSNumber class]]) {
        self.hbd_statusBarHidden = [statusBarHidden boolValue];
    }

    id backInteractive = options[@"backInteractive"];
    if ([backInteractive isKindOfClass:[NSNumber class]]) {
        self.hbd_backInteractive = [backInteractive boolValue];
    }
}

- (void)updateOptions:(NSDictionary *)options {
    if (![options isKindOfClass:[NSDictionary class]]) {
        return;
    }
    self.options = [HBDUtils mergeItem:options withTarget:self.options ?: @{}];

    NSMutableDictionary *target = [options mutableCopy];
    [self applyOptions:target];

    if ([options[@"screenBackgroundColor"] isKindOfClass:[NSString class]] && [self isViewLoaded]) {
        [self setScreenBackgroundColor];
    }

    if (options[@"statusBarHidden"] || options[@"statusBarStyle"]) {
        [self syncModalStatusBarCapture];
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
