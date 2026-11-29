#import "HBDReactViewController.h"

#import "HBDGlobalStyle.h"
#import "HBDNativeEvent.h"
#import "HBDReactBridgeManager.h"
#import "HBDRootView.h"
#import "HBDUtils.h"

#import <React/RCTConvert.h>

@interface HBDReactViewController ()

@property(nonatomic, strong, readwrite) HBDRootView *rootView;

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
    [self.lifecycleStateMachine handleReload];
}

- (void)loadView {
    RCTHost *rctHost = [HBDReactBridgeManager get].rctHost;
    RCTFabricSurface *surface = [rctHost createSurfaceWithModuleName:self.moduleName initialProperties:[self propsWithSceneId]];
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
        CGRect targetFrame = self.view.bounds;
        if (!CGRectEqualToRect(self.rootView.frame, targetFrame)) {
            [self.rootView setFrame:targetFrame];
        }
    }
}

- (NSDictionary *)propsWithSceneId {
    NSMutableDictionary *props;
    if (self.props) {
        props = [self.props mutableCopy];
    } else {
        props = [@{} mutableCopy];
    }
    props[@"sceneId"] = self.hbd_sceneId;
    return props;
}

- (void)setAppProperties:(NSDictionary *)props {
    [super setAppProperties:props];
    if ([HBDReactBridgeManager get].isReactModuleRegisterCompleted) {
        self.rootView.appProperties = [self propsWithSceneId];
    }
}

- (void)signalFirstRenderComplete {
    [self.lifecycleStateMachine markFirstRenderComplete];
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
