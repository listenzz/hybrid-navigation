#import "HBDNavigationController.h"

#import "HBDViewController.h"
#import "HBDNativeEvent.h"
#import "HBDOrientationCoordinator.h"
#import "HBDReactBridgeManager.h"

#import <React/RCTLog.h>
#import <React/RCTUtils.h>

@interface HBDNavigationController () <UINavigationControllerDelegate, UIGestureRecognizerDelegate>

@property(nonatomic, weak) UIViewController *poppingViewController;
@property(nonatomic, weak) UIViewController *poppingHandledEntry;
@property(nonatomic, assign) NSInteger poppingRequestCode;
@property(nonatomic, copy, nullable) NSString *poppingCallerSceneId;
@property(nonatomic, assign, readwrite, getter=isAwaitingPopResult) BOOL awaitingPopResult;
@property(nonatomic, copy) NSArray<UIViewController *> *trackedViewControllers;
@property(nonatomic, strong) UIScreenEdgePanGestureRecognizer *interceptedPopGestureRecognizer;

- (void)hideSystemNavigationBar;
- (void)updatePopGestureEnabled;

@end

@implementation HBDNavigationController

- (void)dealloc {
    RCTLogInfo(@"[Navigation] %s", __FUNCTION__);
}

- (instancetype)initWithRootViewController:(UIViewController *)rootViewController {
    if (self = [super initWithNavigationBarClass:nil toolbarClass:nil]) {
        self.viewControllers = @[rootViewController];
        _trackedViewControllers = @[rootViewController];
    }
    return self;
}

- (UIViewController *)childViewControllerForStatusBarHidden {
    return self.topViewController;
}

- (UIViewController *)childViewControllerForStatusBarStyle {
    return self.topViewController;
}

- (UIViewController *)childViewControllerForHomeIndicatorAutoHidden {
    return self.topViewController;
}

- (void)hideSystemNavigationBar {
    [super setNavigationBarHidden:YES animated:NO];
    self.navigationBar.hidden = YES;
}

- (void)viewDidLoad {
    [super viewDidLoad];
    self.definesPresentationContext = NO;

    self.interactivePopGestureRecognizer.delegate = self;

    UIScreenEdgePanGestureRecognizer *interceptedPopGestureRecognizer =
        [[UIScreenEdgePanGestureRecognizer alloc] initWithTarget:self action:@selector(handleInterceptedPopGesture:)];
    interceptedPopGestureRecognizer.edges =
        self.view.effectiveUserInterfaceLayoutDirection == UIUserInterfaceLayoutDirectionRightToLeft
            ? UIRectEdgeRight
            : UIRectEdgeLeft;
    interceptedPopGestureRecognizer.delegate = self;
    [self.view addGestureRecognizer:interceptedPopGestureRecognizer];
    self.interceptedPopGestureRecognizer = interceptedPopGestureRecognizer;

    [self updatePopGestureEnabled];

    self.delegate = self;
    [self hideSystemNavigationBar];
}

- (void)viewWillAppear:(BOOL)animated {
    [super viewWillAppear:animated];
    [self hideSystemNavigationBar];
}

- (void)viewDidAppear:(BOOL)animated {
    [super viewDidAppear:animated];
    [self hideSystemNavigationBar];
}

- (void)setNavigationBarHidden:(BOOL)hidden animated:(BOOL)animated {
    [self hideSystemNavigationBar];
}

- (void)setDelegate:(id <UINavigationControllerDelegate>)delegate {
    if (delegate == self || !self.delegate) {
        [super setDelegate:delegate];
    }
}

- (void)updatePopGestureEnabled {
    if (!self.isViewLoaded) {
        return;
    }
    BOOL enabled = self.viewControllers.count > 1;
    self.interactivePopGestureRecognizer.enabled = enabled;
    self.interceptedPopGestureRecognizer.enabled = enabled;
}

- (nullable UIViewController *)eligibleActiveViewControllerForBackPop {
    if (self.transitionCoordinator || self.viewControllers.count <= 1) {
        return nil;
    }
    UIViewController *topVC = self.topViewController;
    UIViewController *activeVC = [[HBDReactBridgeManager get] primaryViewControllerInHierarchy:topVC] ?: topVC;
    if ([activeVC isKindOfClass:[HBDViewController class]] &&
        [[HBDOrientationCoordinator shared] resolvedOrientationForViewController:(HBDViewController *)activeVC] == HBDScreenOrientationLandscape) {
        return nil;
    }
    if (!topVC.hbd_backInteractive || !activeVC.hbd_backInteractive) {
        return nil;
    }
    return activeVC;
}

- (void)handleInterceptedPopGesture:(UIScreenEdgePanGestureRecognizer *)gestureRecognizer {
    if (gestureRecognizer.state != UIGestureRecognizerStateBegan) {
        return;
    }
    UIViewController *activeVC = [self eligibleActiveViewControllerForBackPop];
    if (!activeVC || !activeVC.hbd_interceptBackPop) {
        return;
    }
    if ([HBDReactBridgeManager get].isReactModuleRegisterCompleted && activeVC.hbd_sceneId.length > 0) {
        HBDNativeEvent *event = [HBDNativeEvent getInstance];
        if (event) {
            [event emitOnBeforeRemoveRequest:@{
                @"sceneId": activeVC.hbd_sceneId,
                @"action": @"back",
            }];
        }
    }
}

- (BOOL)gestureRecognizer:(UIGestureRecognizer *)gestureRecognizer shouldReceiveTouch:(UITouch *)touch {
    if (gestureRecognizer == self.interactivePopGestureRecognizer) {
        UIViewController *activeVC = [self eligibleActiveViewControllerForBackPop];
        return activeVC != nil && !activeVC.hbd_interceptBackPop;
    }
    if (gestureRecognizer == self.interceptedPopGestureRecognizer) {
        UIViewController *activeVC = [self eligibleActiveViewControllerForBackPop];
        return activeVC != nil && activeVC.hbd_interceptBackPop;
    }
    return YES;
}

- (BOOL)gestureRecognizerShouldBegin:(UIGestureRecognizer *)gestureRecognizer {
    if (gestureRecognizer == self.interactivePopGestureRecognizer) {
        UIViewController *activeVC = [self eligibleActiveViewControllerForBackPop];
        return activeVC != nil && !activeVC.hbd_interceptBackPop;
    }
    if (gestureRecognizer == self.interceptedPopGestureRecognizer) {
        UIViewController *activeVC = [self eligibleActiveViewControllerForBackPop];
        return activeVC != nil && activeVC.hbd_interceptBackPop;
    }
    return YES;
}

- (BOOL)gestureRecognizer:(UIGestureRecognizer *)gestureRecognizer shouldBeRequiredToFailByGestureRecognizer:(UIGestureRecognizer *)otherGestureRecognizer {
    if (gestureRecognizer == self.interactivePopGestureRecognizer ||
        gestureRecognizer == self.interceptedPopGestureRecognizer) {
        if (otherGestureRecognizer == self.interactivePopGestureRecognizer ||
            otherGestureRecognizer == self.interceptedPopGestureRecognizer) {
            return NO;
        }
        return YES;
    }
    return NO;
}

- (void)clearPendingPopTracking {
    self.poppingViewController = nil;
    self.poppingHandledEntry = nil;
    self.poppingRequestCode = 0;
    self.poppingCallerSceneId = nil;
    self.awaitingPopResult = NO;
}

- (void)attachCancelCleanupIfNeededForPoppingController:(UIViewController *)poppingVC {
    id<UIViewControllerTransitionCoordinator> coordinator = self.transitionCoordinator;
    if (!coordinator || !poppingVC) {
        return;
    }
    __weak HBDNavigationController *weakSelf = self;
    __weak UIViewController *weakPopping = poppingVC;
    [coordinator animateAlongsideTransition:nil completion:^(id<UIViewControllerTransitionCoordinatorContext> context) {
        HBDNavigationController *strongSelf = weakSelf;
        if (strongSelf && context.isCancelled && strongSelf.poppingViewController == weakPopping) {
            [strongSelf clearPendingPopTracking];
            [strongSelf.topViewController hbd_syncVisibilityRecursively];
        }
    }];
}

- (BOOL)shouldReconcileImmediatelyWithAnimated:(BOOL)animated {
    return !animated || !self.viewIfLoaded.window;
}

- (void)reconcileViewControllersForVisibleController:(nullable UIViewController *)viewController {
    UIViewController *poppingVC = self.poppingViewController;
    UIViewController *handledEntry = self.poppingHandledEntry;
    NSInteger requestCode = self.poppingRequestCode;
    NSString *callerSceneId = self.poppingCallerSceneId;
    BOOL wasAwaitingPopResult = self.awaitingPopResult;
    [self clearPendingPopTracking];

    NSArray<UIViewController *> *previous = self.trackedViewControllers;
    NSArray<UIViewController *> *current = [self.viewControllers copy];
    self.trackedViewControllers = current;
    [self updatePopGestureEnabled];

    if (poppingVC && poppingVC != viewController && ![current containsObject:poppingVC]) {
        UIViewController *resultCarrier = [UIViewController hbd_resolveResultCarrier:poppingVC];
        UIViewController *callerVC = callerSceneId.length > 0
            ? [[HBDReactBridgeManager get] viewControllerBySceneId:callerSceneId]
            : nil;
        UIViewController *recipient = callerVC ?: viewController;
        [recipient hbd_didReceiveResultCode:resultCarrier.hbd_resultCode
                                 resultData:resultCarrier.hbd_resultData
                                requestCode:requestCode];
    }

    for (UIViewController *vc in previous) {
        if (![current containsObject:vc]) {
            if (vc != handledEntry && vc.hbd_requestCode != 0 && vc.hbd_pushCallerSceneId.length > 0) {
                UIViewController *callerVC = [[HBDReactBridgeManager get] viewControllerBySceneId:vc.hbd_pushCallerSceneId];
                if (callerVC) {
                    [callerVC hbd_didReceiveResultCode:HBDResultCancel
                                            resultData:nil
                                           requestCode:vc.hbd_requestCode];
                }
            }
            [vc hbd_markDestroyedRecursively];
        }
    }

    if (wasAwaitingPopResult && viewController != nil) {
        [viewController hbd_syncVisibilityRecursively];
    }
}

- (void)pushViewController:(UIViewController *)viewController animated:(BOOL)animated {
    BOOL wasAwaitingPopResult = self.awaitingPopResult;
    [self clearPendingPopTracking];
    [super pushViewController:viewController animated:animated];
    [self updatePopGestureEnabled];
    if ([self shouldReconcileImmediatelyWithAnimated:animated]) {
        self.trackedViewControllers = [self.viewControllers copy];
    }
    if (wasAwaitingPopResult &&
        ([self shouldReconcileImmediatelyWithAnimated:animated] || self.transitionCoordinator == nil)) {
        [self.topViewController hbd_syncVisibilityRecursively];
    }
}

- (void)setViewControllers:(NSArray<UIViewController *> *)viewControllers animated:(BOOL)animated {
    BOOL wasAwaitingPopResult = self.awaitingPopResult;
    [self clearPendingPopTracking];
    [super setViewControllers:viewControllers animated:animated];
    if ([self shouldReconcileImmediatelyWithAnimated:animated] || self.transitionCoordinator == nil) {
        [self reconcileViewControllersForVisibleController:self.topViewController];
    }
    if (wasAwaitingPopResult) {
        [self.topViewController hbd_syncVisibilityRecursively];
    }
}

- (void)navigationController:(UINavigationController *)navigationController willShowViewController:(UIViewController *)viewController animated:(BOOL)animated {
    // 在转场动画开始前强制隐藏导航栏，防止第一次 push 时闪现系统返回按钮
    [self hideSystemNavigationBar];
}

- (void)navigationController:(UINavigationController *)navigationController didShowViewController:(UIViewController *)viewController animated:(BOOL)animated {
    [self hideSystemNavigationBar];
    [self updatePopGestureEnabled];
    [self reconcileViewControllersForVisibleController:viewController];
}

- (void)beginTrackingPopWithPoppingController:(UIViewController *)trackedPopping
                                 handledEntry:(UIViewController *)handledEntry {
    self.poppingViewController = trackedPopping;
    self.poppingHandledEntry = handledEntry;
    self.poppingRequestCode = handledEntry.hbd_requestCode;
    self.poppingCallerSceneId = handledEntry.hbd_pushCallerSceneId;
    self.awaitingPopResult = YES;
}

- (void)finishTrackingPopWithPopped:(BOOL)didPop
                           animated:(BOOL)animated
                     trackedPopping:(UIViewController *)trackedPopping {
    if (!didPop) {
        BOOL wasAwaitingPopResult = self.awaitingPopResult;
        [self clearPendingPopTracking];
        if (wasAwaitingPopResult) {
            [self.topViewController hbd_syncVisibilityRecursively];
        }
        return;
    }

    if ([self shouldReconcileImmediatelyWithAnimated:animated] ||
        (self.awaitingPopResult && self.transitionCoordinator == nil)) {
        [self reconcileViewControllersForVisibleController:self.topViewController];
    } else {
        [self attachCancelCleanupIfNeededForPoppingController:trackedPopping];
    }
}

- (UIViewController *)popViewControllerAnimated:(BOOL)animated {
    NSArray<UIViewController *> *stack = self.viewControllers;
    BOOL shouldTrackPop = stack.count > 1;
    UIViewController *trackedPopping = nil;
    if (shouldTrackPop) {
        trackedPopping = self.topViewController;
        [self beginTrackingPopWithPoppingController:trackedPopping handledEntry:trackedPopping];
    }

    UIViewController *popped = [super popViewControllerAnimated:animated];
    if (shouldTrackPop) {
        [self finishTrackingPopWithPopped:(popped != nil) animated:animated trackedPopping:trackedPopping];
    }
    return popped;
}

- (NSArray<UIViewController *> *)popToViewController:(UIViewController *)viewController animated:(BOOL)animated {
    NSArray<UIViewController *> *stack = self.viewControllers;
    NSUInteger targetIndex = [stack indexOfObject:viewController];
    BOOL shouldTrackPop = targetIndex != NSNotFound && targetIndex + 1 < stack.count;
    UIViewController *trackedPopping = nil;
    if (shouldTrackPop) {
        trackedPopping = self.topViewController;
        [self beginTrackingPopWithPoppingController:trackedPopping handledEntry:stack[targetIndex + 1]];
    }

    NSArray<UIViewController *> *popped = [super popToViewController:viewController animated:animated];
    if (shouldTrackPop) {
        [self finishTrackingPopWithPopped:(popped.count > 0) animated:animated trackedPopping:trackedPopping];
    }
    return popped;
}

- (NSArray<UIViewController *> *)popToRootViewControllerAnimated:(BOOL)animated {
    NSArray<UIViewController *> *stack = self.viewControllers;
    BOOL shouldTrackPop = stack.count > 1;
    UIViewController *trackedPopping = nil;
    if (shouldTrackPop) {
        trackedPopping = self.topViewController;
        [self beginTrackingPopWithPoppingController:trackedPopping handledEntry:stack[1]];
    }

    NSArray<UIViewController *> *popped = [super popToRootViewControllerAnimated:animated];
    if (shouldTrackPop) {
        [self finishTrackingPopWithPopped:(popped.count > 0) animated:animated trackedPopping:trackedPopping];
    }
    return popped;
}

@end
