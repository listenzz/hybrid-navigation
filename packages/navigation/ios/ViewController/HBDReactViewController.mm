#import "HBDReactViewController.h"

#import "HBDReactBridgeManager.h"
#import "HBDRootView.h"
#import "HBDUtils.h"
#import "HBDNativeEvent.h"
#import "GlobalStyle.h"

#import <React/RCTConvert.h>

@interface HBDReactViewController ()

@property(nonatomic, assign) BOOL firstRenderCompleted;
@property(nonatomic, assign) BOOL viewAppeared;
@property(nonatomic, assign) BOOL appearanceEventSent;
@property(nonatomic, assign) BOOL appearanceEventScheduled;
@property(nonatomic, assign) NSUInteger appearanceEventGeneration;
@property(nonatomic, strong, readwrite) HBDRootView *rootView;

@end

@implementation HBDReactViewController {
    NSArray *_reactViewConstraints;
}

- (void)syncRootViewBackgroundColor {
    if (!self.rootView) {
        return;
    }

    UIColor *backgroundColor = self.view.backgroundColor ?: UIColor.clearColor;
    self.rootView.backgroundColor = backgroundColor;
}

- (void)dealloc {
    [[NSNotificationCenter defaultCenter] removeObserver:self name:RCTBridgeWillReloadNotification object:nil];
    RCTLogInfo(@"[Navigation] 销毁页面 %@", self.moduleName);
}

- (instancetype)initWithModuleName:(NSString *)moduleName props:(NSDictionary *)props options:(NSDictionary *)options {
    if (self = [super initWithModuleName:moduleName props:props options:options]) {
        [[NSNotificationCenter defaultCenter] addObserver:self selector:@selector(handleReload)
                                                     name:RCTBridgeWillReloadNotification object:nil];
    }
    return self;
}

- (void)handleReload {
    self.firstRenderCompleted = NO;
    self.appearanceEventGeneration += 1;
    self.appearanceEventScheduled = NO;
    self.appearanceEventSent = NO;
}

- (void)loadView {
	RCTHost *rctHost = [HBDReactBridgeManager get].rctHost;
	RCTFabricSurface *surface = [rctHost createSurfaceWithModuleName:self.moduleName initialProperties:[self propsWithSceneId]];
	HBDRootView *rootView = [[HBDRootView alloc] initWithSurface:(id)surface];
    self.rootView = rootView;
	rootView.autoresizingMask = UIViewAutoresizingFlexibleWidth | UIViewAutoresizingFlexibleHeight;
	self.view = [[UIView alloc] init];
	self.view.backgroundColor = [GlobalStyle globalStyle].screenBackgroundColor;
	self.view.autoresizingMask = UIViewAutoresizingFlexibleWidth | UIViewAutoresizingFlexibleHeight;
    [self syncRootViewBackgroundColor];
    [self.view addSubview:rootView];
    RCTLogInfo(@"[Navigation] 加载页面 %@", self.moduleName);
}

- (void)viewDidLoad {
    [super viewDidLoad];
    [self syncRootViewBackgroundColor];
    [self updateReactViewFrame];
}

- (void)viewDidLayoutSubviews {
    [super viewDidLayoutSubviews];
    [self updateReactViewFrame];
    [self scheduleAppearEventAfterLayout];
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
    props[@"sceneId"] = self.sceneId;
    return props;
}

- (void)setAppProperties:(NSDictionary *)props {
    [super setAppProperties:props];
    if ([HBDReactBridgeManager get].isReactModuleRegisterCompleted) {
        self.rootView.appProperties = [self propsWithSceneId];
    }
}

// Appearance can start before UIKit has attached and laid out the new scene.
// Flush that layout first, then notify JS on the next main-queue turn so child
// safe-area measurements are enqueued before visibility-dependent content.
- (void)scheduleAppearEventAfterLayout {
    if (!self.firstRenderCompleted || !self.viewAppeared || self.appearanceEventSent ||
        self.appearanceEventScheduled || !self.isViewLoaded || !self.view.window ||
        self.view.bounds.size.width <= 0 || self.view.bounds.size.height <= 0) {
        return;
    }
    self.appearanceEventScheduled = YES;
    NSUInteger generation = self.appearanceEventGeneration;
    __weak HBDReactViewController *weakSelf = self;
    dispatch_async(dispatch_get_main_queue(), ^{
        HBDReactViewController *controller = weakSelf;
        if (!controller || controller.appearanceEventGeneration != generation) {
            return;
        }
        [controller.view.window layoutIfNeeded];
        [controller.view layoutIfNeeded];
        [controller.rootView layoutIfNeeded];
        dispatch_async(dispatch_get_main_queue(), ^{
            HBDReactViewController *current = weakSelf;
            if (!current || current.appearanceEventGeneration != generation) {
                return;
            }
            current.appearanceEventScheduled = NO;
            if (!current.firstRenderCompleted || !current.viewAppeared ||
                current.appearanceEventSent || !current.view.window ||
                current.view.bounds.size.width <= 0 || current.view.bounds.size.height <= 0) {
                return;
            }
            current.appearanceEventSent = YES;
            [current emitAppearEvent];
        });
    });
}

- (void)emitAppearEvent {
    [[HBDNativeEvent getInstance] emitOnComponentAppear:@{@"sceneId": self.sceneId}];
}

- (void)emitDisappearEvent {
    [[HBDNativeEvent getInstance] emitOnComponentDisappear:@{@"sceneId": self.sceneId}];
}

- (void)finishAppearance {
    self.viewAppeared = NO;
    self.appearanceEventGeneration += 1;
    self.appearanceEventScheduled = NO;
    if (self.appearanceEventSent) {
        self.appearanceEventSent = NO;
        [self emitDisappearEvent];
    }
}

- (void)viewWillAppear:(BOOL)animated {
    [super viewWillAppear:animated];
    id <UIViewControllerTransitionCoordinator> coordinator = self.transitionCoordinator;
    if (coordinator && !coordinator.interactive) {
        self.viewAppeared = YES;
        [self scheduleAppearEventAfterLayout];
    }
}

- (void)viewDidAppear:(BOOL)animated {
    [super viewDidAppear:animated];
    self.viewAppeared = YES;
    [self scheduleAppearEventAfterLayout];
}

- (void)viewWillDisappear:(BOOL)animated {
    [super viewWillDisappear:animated];
    id <UIViewControllerTransitionCoordinator> coordinator = self.transitionCoordinator;
    if (coordinator && !coordinator.interactive && self.viewAppeared) {
        [self finishAppearance];
    }
}

- (void)viewDidDisappear:(BOOL)animated {
    [super viewDidDisappear:animated];
    if (self.viewAppeared) {
        [self finishAppearance];
    }
}

- (void)signalFirstRenderComplete {
    if (self.firstRenderCompleted) {
        return;
    }
    self.firstRenderCompleted = YES;
    [self scheduleAppearEventAfterLayout];
}

- (void)didReceiveResultCode:(NSInteger)resultCode resultData:(NSDictionary *)data requestCode:(NSInteger)requestCode {
    [super didReceiveResultCode:resultCode resultData:data requestCode:requestCode];
	[[HBDNativeEvent getInstance] emitOnResult:@{
		@"requestCode": @(requestCode),
		@"resultCode": @(resultCode),
		@"resultData": RCTNullIfNil(data),
		@"sceneId": self.sceneId,
	}];
}


@end
