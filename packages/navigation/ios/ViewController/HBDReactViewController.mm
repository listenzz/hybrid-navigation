#import "HBDReactViewController.h"

#import "HBDDrawerController.h"
#import "HBDGlobalStyle.h"
#import "HBDNativeEvent.h"
#import "HBDOrientationCoordinator.h"
#import "HBDReactBridgeManager.h"
#import "HBDRootView.h"
#import "HBDUtils.h"

#import <React/RCTConvert.h>

@interface HBDReactViewController ()

@property(nonatomic, strong, readwrite) HBDRootView *rootView;
@property(nonatomic, copy, nullable) dispatch_block_t pushPrewarmCompletion;
@property(nonatomic, assign) NSUInteger pushPrewarmGeneration;
@property(nonatomic, assign) BOOL hostingPrewarmedRoot;

@end

@implementation HBDReactViewController

- (void)syncRootViewBackgroundColor {
    if (!self.rootView) {
        return;
    }

    UIColor *backgroundColor = self.view.backgroundColor ?: UIColor.clearColor;
    self.rootView.backgroundColor = backgroundColor;
}

- (void)dealloc {
    if (_hostingPrewarmedRoot) {
        [_rootView removeFromSuperview];
    }
    [[HBDReactBridgeManager get] unregisterPrewarmingViewController:self];
    [[NSNotificationCenter defaultCenter] removeObserver:self name:HBDReactBridgeWillReloadNotification object:nil];
    RCTLogInfo(@"[Navigation] 销毁页面 %@", self.moduleName);
}

- (instancetype)initWithModuleName:(NSString *)moduleName props:(NSDictionary *)props options:(NSDictionary *)options {
    if (self = [super initWithModuleName:moduleName props:props options:options]) {
        [[NSNotificationCenter defaultCenter] addObserver:self selector:@selector(handleReload)
                                                     name:HBDReactBridgeWillReloadNotification object:nil];
        __weak HBDReactViewController *weakSelf = self;
        self.lifecycleStateMachine.readyForVisibleCheck = ^BOOL(BOOL flushLayout) {
            HBDReactViewController *controller = weakSelf;
            if (!controller || !controller.isViewLoaded || !controller.view.window) {
                return NO;
            }
            if (flushLayout) {
                [controller.view.window layoutIfNeeded];
                [controller.view layoutIfNeeded];
                [controller.rootView layoutIfNeeded];
            }
            return controller.view.window != nil &&
                controller.view.bounds.size.width > 0 &&
                controller.view.bounds.size.height > 0;
        };
    }
    return self;
}

- (BOOL)isNativeManagedLifecycle {
    return NO;
}

- (void)handleReload {
    [self cancelPushPrewarm];
    [self.lifecycleStateMachine handleReload];
}

- (void)loadView {
    RCTHost *rctHost = [HBDReactBridgeManager get].rctHost;
    RCTFabricSurface *surface = [rctHost createSurfaceWithModuleName:self.moduleName initialProperties:[self initialPropertiesForSurface]];
    HBDRootView *rootView = [[HBDRootView alloc] initWithSurface:(id)surface];
    self.rootView = rootView;
    rootView.autoresizingMask = UIViewAutoresizingFlexibleWidth | UIViewAutoresizingFlexibleHeight;
    self.view = [[UIView alloc] init];
    self.view.backgroundColor = [self hbd_globalStyle].screenBackgroundColor;
    self.view.autoresizingMask = UIViewAutoresizingFlexibleWidth | UIViewAutoresizingFlexibleHeight;
    [self syncRootViewBackgroundColor];
    [self.view addSubview:rootView];
    [self.lifecycleStateMachine markMounted];
    RCTLogInfo(@"[Navigation] 加载页面 %@", self.moduleName);
}

- (void)viewIsAppearing:(BOOL)animated {
    [super viewIsAppearing:animated];
    [self restorePrewarmedRoot];
}

- (void)restorePrewarmedRoot {
    if (!self.hostingPrewarmedRoot) {
        return;
    }
    self.hostingPrewarmedRoot = NO;
    [self.view addSubview:self.rootView];
    self.rootView.frame = self.view.bounds;
    self.rootView.hidden = NO;
}

- (void)viewDidLoad {
    [super viewDidLoad];
    [self syncRootViewBackgroundColor];
    [self updateReactViewFrame];
}

- (void)viewWillTransitionToSize:(CGSize)size withTransitionCoordinator:(id<UIViewControllerTransitionCoordinator>)coordinator {
    [super viewWillTransitionToSize:size withTransitionCoordinator:coordinator];
    if (!self.isViewLoaded || !self.rootView || !coordinator) {
        return;
    }
    [self.rootView prepareForSizeTransitionWithCoordinator:coordinator];
}

- (void)viewDidLayoutSubviews {
    [self updateReactViewFrame];
    [super viewDidLayoutSubviews];
}

- (void)updateReactViewFrame {
    if (self.isViewLoaded && self.rootView) {
        CGRect targetFrame = self.rootView.superview.bounds;
        if (!CGRectEqualToRect(self.rootView.frame, targetFrame)) {
            [self.rootView setFrame:targetFrame];
        }
    }
}

- (NSMutableDictionary *)propsWithSceneId {
    NSMutableDictionary *props;
    if (self.props) {
        props = [self.props mutableCopy];
    } else {
        props = [@{} mutableCopy];
    }
    props[@"sceneId"] = self.hbd_sceneId;
    return props;
}

- (NSDictionary *)initialPropertiesForSurface {
    NSMutableDictionary *props = [self propsWithSceneId];
    if (props[@"initialMetrics"] == nil && [self hbd_globalStyle].injectInitialMetrics) {
        NSDictionary *initialMetrics = [self buildInitialMetrics];
        if (initialMetrics) {
            props[@"initialMetrics"] = initialMetrics;
        }
    }
    return props;
}

- (BOOL)isInsideDrawerMenu {
    HBDDrawerController *drawer = [self hbd_drawerController];
    if (!drawer || !drawer.menuController) {
        return NO;
    }
    UIViewController *current = self;
    while (current != nil) {
        if (current == drawer.menuController) {
            return YES;
        }
        current = current.parentViewController;
    }
    return NO;
}

- (BOOL)isFullscreenModalPresentationStyle:(UIModalPresentationStyle)style {
    return style == UIModalPresentationFullScreen ||
        style == UIModalPresentationOverFullScreen ||
        style == UIModalPresentationCurrentContext ||
        style == UIModalPresentationOverCurrentContext;
}

- (BOOL)canUseCurrentWindowGeometry {
    // Tab 根页与 Drawer 侧栏容器不按全屏窗口几何预热，避免与 TabBar / 非全屏尺寸产生首帧偏差。
    if (self.tabBarController != nil || self.options[@"tabItem"] != nil || [self isInsideDrawerMenu]) {
        return NO;
    }
    BOOL isPresentedScene = self.presentingViewController != nil ||
        self.navigationController.presentingViewController != nil ||
        self.hbd_presentingSceneId.length > 0 ||
        self.navigationController.hbd_presentingSceneId.length > 0;
    if (isPresentedScene) {
        UIViewController *host = self.navigationController ?: self;
        if (![self isFullscreenModalPresentationStyle:host.modalPresentationStyle] &&
            ![self isFullscreenModalPresentationStyle:self.modalPresentationStyle]) {
            return NO;
        }
    }

    HBDOrientationCoordinator *coordinator = [HBDOrientationCoordinator shared];
    UIWindow *window = [coordinator windowForViewController:self];
    if (!window || ![coordinator isWindowOrientationCompatibleForViewController:self window:window]) {
        return NO;
    }

    UIWindowScene *windowScene = window.windowScene;
    if (!windowScene) {
        return NO;
    }
    BOOL currentStatusHidden = windowScene.statusBarManager.statusBarHidden;
    BOOL inheritsStatusBar = (self.modalPresentationStyle == UIModalPresentationOverFullScreen &&
        self.options[@"statusBarHidden"] == nil);
    if (!inheritsStatusBar && currentStatusHidden != [self prefersStatusBarHidden]) {
        return NO;
    }

    return YES;
}

- (nullable NSDictionary *)buildInitialMetrics {
    if (![self canUseCurrentWindowGeometry]) {
        return nil;
    }

    UIWindow *window = [[HBDOrientationCoordinator shared] windowForViewController:self];
    UIView *container = self.parentViewController.viewIfLoaded;
    if (!window || CGRectIsEmpty(window.bounds) || window.hidden ||
        (container && (container.window != window || !CGRectEqualToRect([container convertRect:container.bounds toView:window], window.bounds)))) {
        return nil;
    }

    UIEdgeInsets insets = window.safeAreaInsets;
    CGRect frame = window.bounds;
    return @{
        @"insets": @{
            @"top": @(insets.top),
            @"right": @(insets.right),
            @"bottom": @(insets.bottom),
            @"left": @(insets.left),
        },
        @"frame": @{
            @"x": @(frame.origin.x),
            @"y": @(frame.origin.y),
            @"width": @(frame.size.width),
            @"height": @(frame.size.height),
        },
    };
}

- (void)setAppProperties:(NSDictionary *)props {
    [super setAppProperties:props];
    if ([HBDReactBridgeManager get].isReactModuleRegisterCompleted) {
        self.rootView.appProperties = [self propsWithSceneId];
    }
}

- (BOOL)shouldPrewarmPush {
    id value = self.options[@"prewarmPush"];
    if ([value isKindOfClass:[NSNumber class]]) {
        return [value boolValue];
    }
    return [self hbd_globalStyle].prewarmPush;
}

- (BOOL)prepareForAnimatedPushInView:(UIView *)hostView timeout:(NSTimeInterval)timeout completion:(dispatch_block_t)completion {
    if (![self shouldPrewarmPush] || !completion || !hostView.window || CGRectIsEmpty(hostView.bounds) || ![self canUseCurrentWindowGeometry]) {
        return NO;
    }

    self.pushPrewarmGeneration += 1;
    NSUInteger generation = self.pushPrewarmGeneration;
    self.pushPrewarmCompletion = [completion copy];

    [[HBDReactBridgeManager get] registerPrewarmingViewController:self];

    // Keep UIKit's window geometry available to Fabric descendants during prewarm.
    // The controller itself enters the hierarchy only when UIKit performs the push.
    [self loadViewIfNeeded];
    self.hostingPrewarmedRoot = YES;
    self.rootView.hidden = YES;
    [hostView insertSubview:self.rootView atIndex:0];
    [self updateReactViewFrame];
    [self.view layoutIfNeeded];
    [self.rootView layoutIfNeeded];

    if (self.lifecycleStateMachine.isFirstRendered) {
        __weak HBDReactViewController *weakSelf = self;
        dispatch_async(dispatch_get_main_queue(), ^{
            HBDReactViewController *strongSelf = weakSelf;
            if (strongSelf && strongSelf.pushPrewarmGeneration == generation) {
                [strongSelf finishPushPrewarmWait];
            }
        });
        return YES;
    }

    NSTimeInterval safeTimeout = timeout > 0 ? timeout : 0.18;
    __weak HBDReactViewController *weakSelf = self;
    dispatch_after(dispatch_time(DISPATCH_TIME_NOW, (int64_t)(safeTimeout * NSEC_PER_SEC)), dispatch_get_main_queue(), ^{
        HBDReactViewController *strongSelf = weakSelf;
        if (strongSelf && strongSelf.pushPrewarmGeneration == generation) {
            [strongSelf finishPushPrewarmWait];
        }
    });
    return YES;
}

- (void)finishPushPrewarmWait {
    dispatch_block_t completion = self.pushPrewarmCompletion;
    if (!completion) {
        return;
    }
    self.pushPrewarmCompletion = nil;
    self.pushPrewarmGeneration += 1;
    [[HBDReactBridgeManager get] unregisterPrewarmingViewController:self];
    if (self.isViewLoaded && self.rootView) {
        [self.view layoutIfNeeded];
        [self.rootView layoutIfNeeded];
    }
    completion();
}

- (void)cancelPushPrewarm {
    [self restorePrewarmedRoot];
    self.pushPrewarmCompletion = nil;
    self.pushPrewarmGeneration += 1;
    [[HBDReactBridgeManager get] unregisterPrewarmingViewController:self];
}

- (void)signalFirstRenderComplete {
    [self.lifecycleStateMachine markFirstRenderComplete];
    if (self.pushPrewarmCompletion) {
        NSUInteger generation = self.pushPrewarmGeneration;
        __weak HBDReactViewController *weakSelf = self;
        // 等待当前主队列上的 Fabric 挂载与 HBDRootView surfaceView 挂载完成，再启动 push 动画。
        dispatch_async(dispatch_get_main_queue(), ^{
            HBDReactViewController *strongSelf = weakSelf;
            if (strongSelf && strongSelf.pushPrewarmGeneration == generation) {
                [strongSelf finishPushPrewarmWait];
            }
        });
    }
}

- (void)updateOptions:(NSDictionary *)options {
    [super updateOptions:options];
    if (options[@"screenBackgroundColor"] && [self isViewLoaded]) {
        [self syncRootViewBackgroundColor];
    }
}

- (void)hbd_didReceiveResultCode:(NSInteger)resultCode resultData:(NSDictionary *)data requestCode:(NSInteger)requestCode {
    [super hbd_didReceiveResultCode:resultCode resultData:data requestCode:requestCode];
    HBDNativeEvent *event = [HBDNativeEvent getInstance];
    if (!event) {
        return;
    }
    [event emitOnResult:@{
        @"requestCode": @(requestCode),
        @"resultCode": @(resultCode),
        @"resultData": RCTNullIfNil(data),
        @"sceneId": self.hbd_sceneId,
    }];
}

@end
