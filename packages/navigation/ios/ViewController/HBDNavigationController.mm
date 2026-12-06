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
@property(nonatomic, copy) NSArray<UIViewController *> *trackedViewControllers;

- (void)hideSystemNavigationBar;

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
    self.interactivePopGestureRecognizer.enabled = self.viewControllers.count > 1;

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

- (BOOL)gestureRecognizerShouldBegin:(UIGestureRecognizer *)gestureRecognizer {
    if (gestureRecognizer != self.interactivePopGestureRecognizer) {
        return YES;
    }
    if (self.transitionCoordinator) {
        return NO;
    }

    if (self.viewControllers.count > 1) {
        UIViewController *topVC = self.topViewController;
        UIViewController *activeVC = [[HBDReactBridgeManager get] primaryViewControllerInHierarchy:topVC] ?: topVC;
        if ([activeVC isKindOfClass:[HBDViewController class]] &&
            [[HBDOrientationCoordinator shared] resolvedOrientationForViewController:(HBDViewController *)activeVC] == HBDScreenOrientationLandscape) {
            return NO;
        }
        if (!topVC.hbd_backInteractive || !activeVC.hbd_backInteractive) {
            return NO;
        }
        if (activeVC.hbd_interceptBackPop) {
            if ([HBDReactBridgeManager get].isReactModuleRegisterCompleted && activeVC.hbd_sceneId.length > 0) {
                HBDNativeEvent *event = [HBDNativeEvent getInstance];
                if (event) {
                    [event emitOnBeforeRemoveRequest:@{
                        @"sceneId": activeVC.hbd_sceneId,
                        @"action": @"back",
                    }];
                }
            }
            return NO;
        }
        return YES;
    }
    return NO;
}

- (BOOL)gestureRecognizer:(UIGestureRecognizer *)gestureRecognizer shouldBeRequiredToFailByGestureRecognizer:(UIGestureRecognizer *)otherGestureRecognizer {
    if (gestureRecognizer == self.interactivePopGestureRecognizer) {
        return YES;
    }
    return NO;
}

- (void)clearPendingPopTracking {
    self.poppingViewController = nil;
    self.poppingHandledEntry = nil;
    self.poppingRequestCode = 0;
    self.poppingCallerSceneId = nil;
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
    [self clearPendingPopTracking];

    NSArray<UIViewController *> *previous = self.trackedViewControllers;
    NSArray<UIViewController *> *current = [self.viewControllers copy];
    self.trackedViewControllers = current;
    if (self.isViewLoaded) {
        self.interactivePopGestureRecognizer.enabled = current.count > 1;
    }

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
}

- (void)pushViewController:(UIViewController *)viewController animated:(BOOL)animated {
    [self clearPendingPopTracking];
    [super pushViewController:viewController animated:animated];
    if (self.isViewLoaded) {
        self.interactivePopGestureRecognizer.enabled = self.viewControllers.count > 1;
    }
    if ([self shouldReconcileImmediatelyWithAnimated:animated]) {
        self.trackedViewControllers = [self.viewControllers copy];
    }
}

- (void)setViewControllers:(NSArray<UIViewController *> *)viewControllers animated:(BOOL)animated {
    [self clearPendingPopTracking];
    [super setViewControllers:viewControllers animated:animated];
    if ([self shouldReconcileImmediatelyWithAnimated:animated]) {
        [self reconcileViewControllersForVisibleController:self.topViewController];
    }
}

- (void)navigationController:(UINavigationController *)navigationController willShowViewController:(UIViewController *)viewController animated:(BOOL)animated {
    // 在转场动画开始前强制隐藏导航栏，防止第一次 push 时闪现系统返回按钮
    [self hideSystemNavigationBar];
}

- (void)navigationController:(UINavigationController *)navigationController didShowViewController:(UIViewController *)viewController animated:(BOOL)animated {
    [self hideSystemNavigationBar];
    self.interactivePopGestureRecognizer.enabled = self.viewControllers.count > 1;
    [self reconcileViewControllersForVisibleController:viewController];
}

- (UIViewController *)popViewControllerAnimated:(BOOL)animated {
    NSArray<UIViewController *> *stack = self.viewControllers;
    BOOL shouldTrackPop = stack.count > 1;
    UIViewController *trackedPopping = nil;
    if (shouldTrackPop) {
        trackedPopping = self.topViewController;
        self.poppingViewController = trackedPopping;
        self.poppingHandledEntry = trackedPopping;
        self.poppingRequestCode = trackedPopping.hbd_requestCode;
        self.poppingCallerSceneId = trackedPopping.hbd_pushCallerSceneId;
    }

    UIViewController *popped = [super popViewControllerAnimated:animated];
    if (shouldTrackPop) {
        if (!popped) {
            [self clearPendingPopTracking];
        } else if ([self shouldReconcileImmediatelyWithAnimated:animated]) {
            [self reconcileViewControllersForVisibleController:self.topViewController];
        } else {
            [self attachCancelCleanupIfNeededForPoppingController:trackedPopping];
        }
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
        UIViewController *pushedFromTarget = stack[targetIndex + 1];
        self.poppingViewController = trackedPopping;
        self.poppingHandledEntry = pushedFromTarget;
        self.poppingRequestCode = pushedFromTarget.hbd_requestCode;
        self.poppingCallerSceneId = pushedFromTarget.hbd_pushCallerSceneId;
    }

    NSArray<UIViewController *> *popped = [super popToViewController:viewController animated:animated];
    if (shouldTrackPop) {
        if (popped.count == 0) {
            [self clearPendingPopTracking];
        } else if ([self shouldReconcileImmediatelyWithAnimated:animated]) {
            [self reconcileViewControllersForVisibleController:self.topViewController];
        } else {
            [self attachCancelCleanupIfNeededForPoppingController:trackedPopping];
        }
    }
    return popped;
}

- (NSArray<UIViewController *> *)popToRootViewControllerAnimated:(BOOL)animated {
    NSArray<UIViewController *> *stack = self.viewControllers;
    BOOL shouldTrackPop = stack.count > 1;
    UIViewController *trackedPopping = nil;
    if (shouldTrackPop) {
        trackedPopping = self.topViewController;
        UIViewController *firstPushed = stack[1];
        self.poppingViewController = trackedPopping;
        self.poppingHandledEntry = firstPushed;
        self.poppingRequestCode = firstPushed.hbd_requestCode;
        self.poppingCallerSceneId = firstPushed.hbd_pushCallerSceneId;
    }

    NSArray<UIViewController *> *popped = [super popToRootViewControllerAnimated:animated];
    if (shouldTrackPop) {
        if (popped.count == 0) {
            [self clearPendingPopTracking];
        } else if ([self shouldReconcileImmediatelyWithAnimated:animated]) {
            [self reconcileViewControllersForVisibleController:self.topViewController];
        } else {
            [self attachCancelCleanupIfNeededForPoppingController:trackedPopping];
        }
    }
    return popped;
}

@end
