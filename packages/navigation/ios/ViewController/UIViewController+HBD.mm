#import "UIViewController+HBD.h"

#import "HBDGlobalStyle.h"
#import "HBDNavigationController.h"
#import "HBDOrientationCoordinator.h"
#import "HBDReactBridgeManager.h"
#import "HBDReactViewController.h"
#import "HBDTabBarController.h"
#import "HBDUtils.h"
#import <objc/runtime.h>

#import <React/RCTLog.h>

static const void *kHBDSuppressDismissResultKey = &kHBDSuppressDismissResultKey;
static const void *kHBDPendingDismissCountKey = &kHBDPendingDismissCountKey;

static void HBDBeginAwaitingDismissResult(UIViewController *vc) {
    NSUInteger count = [objc_getAssociatedObject(vc, kHBDPendingDismissCountKey) unsignedIntegerValue];
    objc_setAssociatedObject(vc, kHBDPendingDismissCountKey, @(count + 1), OBJC_ASSOCIATION_COPY_NONATOMIC);
}

static void HBDEndAwaitingDismissResult(UIViewController *vc) {
    NSUInteger count = [objc_getAssociatedObject(vc, kHBDPendingDismissCountKey) unsignedIntegerValue];
    if (count > 1) {
        objc_setAssociatedObject(vc, kHBDPendingDismissCountKey, @(count - 1), OBJC_ASSOCIATION_COPY_NONATOMIC);
    } else {
        objc_setAssociatedObject(vc, kHBDPendingDismissCountKey, nil, OBJC_ASSOCIATION_COPY_NONATOMIC);
    }
}

static BOOL HBDHasTransitioningInChain(NSArray<UIViewController *> *chain) {
    for (UIViewController *vc in chain) {
        if (vc.isBeingDismissed || vc.isBeingPresented) {
            return YES;
        }
    }
    return NO;
}

static BOOL HBDHasDismissingInChain(NSArray<UIViewController *> *chain) {
    for (UIViewController *vc in chain) {
        if (vc.isBeingDismissed) {
            return YES;
        }
    }
    return NO;
}

static BOOL HBDIsOverContextModal(UIViewController * _Nullable vc) {
    if (!vc || [vc isKindOfClass:[UIAlertController class]]) {
        return NO;
    }
    UIModalPresentationStyle style = vc.modalPresentationStyle;
    return style == UIModalPresentationOverFullScreen || style == UIModalPresentationOverCurrentContext;
}

static BOOL HBDIsManagedViewController(UIViewController * _Nullable vc) {
    if (!vc) {
        return NO;
    }
    if ([vc isKindOfClass:[HBDViewController class]] ||
        [vc isKindOfClass:[HBDNavigationController class]] ||
        [vc isKindOfClass:[HBDTabBarController class]] ||
        [vc isKindOfClass:[HBDDrawerController class]]) {
        return YES;
    }
    return [[HBDReactBridgeManager get] hasRegisteredLayoutForViewController:vc];
}

@implementation UIViewController (HBD)

+ (void)load {
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        Class clazz = [self class];
        hbd_exchangeImplementations(clazz, @selector(presentViewController:animated:completion:), @selector(hbd_presentViewController:animated:completion:));
        hbd_exchangeImplementations(clazz, @selector(dismissViewControllerAnimated:completion:), @selector(hbd_dismissViewControllerAnimated:completion:));
    });
}

- (void)hbd_presentViewController:(UIViewController *)viewController animated:(BOOL)animated completion:(void (^)(void))completion {
    BOOL isManaged = HBDIsManagedViewController(viewController);
    if ((isManaged || viewController.hbd_requestCode != 0) &&
        viewController.hbd_presentingSceneId.length == 0) {
        viewController.hbd_presentingSceneId = self.hbd_sceneId;
    }
    HBDViewController *covered = nil;
    if (isManaged && HBDIsOverContextModal(viewController) && self.viewIfLoaded.window != nil && self.presentedViewController == nil) {
        covered = [[HBDReactBridgeManager get] primaryViewControllerInHierarchy:self];
        if (covered) {
            [covered.lifecycleStateMachine markCovered];
        }
    }
    [self hbd_presentViewController:viewController animated:animated completion:completion];
    if (covered && viewController.presentingViewController == nil) {
        [covered.lifecycleStateMachine syncVisibility];
    }
}

- (UIViewController *)hbd_modalHostViewController {
    UIViewController *host = self;
    while (host.parentViewController != nil) {
        host = host.parentViewController;
    }
    return host;
}

- (BOOL)hbd_isCoveredByPresentation {
    UIViewController *host = [self hbd_modalHostViewController];
    UIViewController *presented = host.presentedViewController;
    return presented != nil && !presented.isBeingDismissed && ![presented isKindOfClass:[UIAlertController class]];
}

- (BOOL)hbd_isCoveredInContainers {
    UIViewController *child = self;
    UIViewController *parent = child.parentViewController;
    while (parent != nil) {
        if ([parent isKindOfClass:[UINavigationController class]]) {
            UINavigationController *nav = (UINavigationController *)parent;
            if (nav.topViewController != nil && nav.topViewController != child) {
                return YES;
            }
        } else if ([parent isKindOfClass:[UITabBarController class]]) {
            UITabBarController *tabs = (UITabBarController *)parent;
            if (tabs.selectedViewController != nil && tabs.selectedViewController != child) {
                return YES;
            }
        } else if ([parent isKindOfClass:[HBDDrawerController class]]) {
            HBDDrawerController *drawer = (HBDDrawerController *)parent;
            if (drawer.isMenuOpened) {
                if (child == drawer.contentController) {
                    return YES;
                }
            } else {
                if (child == drawer.menuController) {
                    return YES;
                }
            }
        }
        child = parent;
        parent = child.parentViewController;
    }
    return NO;
}

- (void)hbd_collectLeafSceneIdsInto:(NSMutableArray<NSString *> *)out visited:(NSMutableSet<UIViewController *> *)visited {
    if ([visited containsObject:self]) {
        return;
    }
    [visited addObject:self];
    if ([self isKindOfClass:[HBDViewController class]]) {
        [out addObject:self.hbd_sceneId];
        return;
    }
    if ([self isKindOfClass:[HBDDrawerController class]]) {
        HBDDrawerController *drawer = (HBDDrawerController *)self;
        [drawer.menuController hbd_collectLeafSceneIdsInto:out visited:visited];
        [drawer.contentController hbd_collectLeafSceneIdsInto:out visited:visited];
        return;
    }
    NSArray<UIViewController *> *children = self.childViewControllers;
    for (NSInteger i = (NSInteger)children.count - 1; i >= 0; i--) {
        [children[(NSUInteger)i] hbd_collectLeafSceneIdsInto:out visited:visited];
    }
}

- (NSArray<NSString *> *)hbd_collectLeafSceneIds {
    NSMutableArray<NSString *> *result = [NSMutableArray array];
    [self hbd_collectLeafSceneIdsInto:result visited:[NSMutableSet set]];
    return result;
}

- (BOOL)hbd_isBlockedFromVisibility {
    UIViewController *current = self;
    while (current != nil) {
        if (current.isBeingDismissed) {
            return YES;
        }
        if ([objc_getAssociatedObject(current, kHBDPendingDismissCountKey) unsignedIntegerValue] > 0) {
            return YES;
        }
        UIViewController *presented = current.presentedViewController;
        if (presented &&
            HBDIsManagedViewController(presented) &&
            HBDIsOverContextModal(presented)) {
            return YES;
        }
        UIViewController *parent = current.parentViewController;
        if ([parent isKindOfClass:[HBDNavigationController class]] &&
            ((HBDNavigationController *)parent).isAwaitingPopResult) {
            return YES;
        }
        current = parent;
    }
    return NO;
}

- (void)hbd_syncVisibilityRecursively {
    [self hbd_syncVisibilityRecursivelyWithVisited:[NSMutableSet set]];
}

- (void)hbd_syncVisibilityRecursivelyWithVisited:(NSMutableSet<UIViewController *> *)visited {
    if ([visited containsObject:self]) {
        return;
    }
    [visited addObject:self];

    if ([self isKindOfClass:[HBDViewController class]]) {
        [((HBDViewController *)self).lifecycleStateMachine syncVisibility];
        return;
    }

    if ([self isKindOfClass:[HBDDrawerController class]]) {
        HBDDrawerController *drawer = (HBDDrawerController *)self;
        [drawer.contentController hbd_syncVisibilityRecursivelyWithVisited:visited];
        if (drawer.isMenuOpened) {
            [drawer.menuController hbd_syncVisibilityRecursivelyWithVisited:visited];
        }
        return;
    }

    if ([self isKindOfClass:[UINavigationController class]]) {
        [((UINavigationController *)self).topViewController hbd_syncVisibilityRecursivelyWithVisited:visited];
        return;
    }

    if ([self isKindOfClass:[UITabBarController class]]) {
        [((UITabBarController *)self).selectedViewController hbd_syncVisibilityRecursivelyWithVisited:visited];
        return;
    }

    for (UIViewController *child in self.childViewControllers) {
        [child hbd_syncVisibilityRecursivelyWithVisited:visited];
    }
}

- (BOOL)hbd_canPresentViewController {
    UIViewController *presented = self.presentedViewController;
    if (presented && !presented.isBeingDismissed) {
        if ([presented isKindOfClass:[HBDReactViewController class]]) {
            HBDReactViewController *vc = (HBDReactViewController *)presented;
            RCTLogInfo(@"[Navigation] Can't present since the scene had present another scene already. %@", vc.moduleName);
        } else {
            RCTLogInfo(@"[Navigation] Can't present since the scene had present another scene already. %@", NSStringFromClass([presented class]));
        }
        return NO;
    }
    return YES;
}

+ (UIViewController *)hbd_resolveResultCarrier:(UIViewController *)carrier {
    if (!carrier || carrier.hbd_hasLocalResult) {
        return carrier;
    }
    HBDViewController *primary = [[HBDReactBridgeManager get] primaryViewControllerInHierarchy:carrier];
    if (primary && primary != carrier && primary.hbd_hasLocalResult) {
        return primary;
    }
    return carrier;
}

- (void)hbd_dismissForRootResetAnimated:(BOOL)animated completion:(void (^)(void))completion {
    objc_setAssociatedObject(self, kHBDSuppressDismissResultKey, @YES, OBJC_ASSOCIATION_COPY_NONATOMIC);
    [self dismissViewControllerAnimated:animated completion:completion];
}

+ (void)hbd_markPresentedChainDestroyed:(NSArray<UIViewController *> *)presentedChain {
    NSMutableSet<UIViewController *> *visited = [NSMutableSet set];
    for (NSInteger i = (NSInteger)presentedChain.count - 1; i >= 0; i--) {
        [presentedChain[(NSUInteger)i] hbd_markDestroyedRecursivelyWithVisited:visited];
    }
}

- (void)hbd_dismissViewControllerAnimated:(BOOL)animated completion:(void (^)(void))completion {
    UIViewController *presented = self.presentedViewController;
    UIViewController *presenting = presented.presentingViewController;
    if (!presented) {
        presenting = self.presentingViewController;
        presented = presenting.presentedViewController;
    }

    NSMutableArray<UIViewController *> *presentedChain = [NSMutableArray array];
    UIViewController *cursor = presented;
    while (cursor != nil && ![presentedChain containsObject:cursor]) {
        [presentedChain addObject:cursor];
        cursor = cursor.presentedViewController;
    }

    BOOL suppressResult = [objc_getAssociatedObject(self, kHBDSuppressDismissResultKey) boolValue] ||
        (presented != nil && [objc_getAssociatedObject(presented, kHBDSuppressDismissResultKey) boolValue]);
    if (suppressResult) {
        objc_setAssociatedObject(self, kHBDSuppressDismissResultKey, nil, OBJC_ASSOCIATION_COPY_NONATOMIC);
        if (presented != nil) {
            objc_setAssociatedObject(presented, kHBDSuppressDismissResultKey, nil, OBJC_ASSOCIATION_COPY_NONATOMIC);
        }
    }

    BOOL shouldHandleDismiss = presented != nil &&
        presenting != nil &&
        ![presented isKindOfClass:[UIAlertController class]] &&
        (HBDIsManagedViewController(presented) || presented.hbd_requestCode != 0);

    if (!shouldHandleDismiss) {
        if (suppressResult && presentedChain.count > 0) {
            [self hbd_dismissViewControllerAnimated:animated completion:^{
                if (presented.presentingViewController == nil) {
                    [UIViewController hbd_markPresentedChainDestroyed:presentedChain];
                }
                if (completion) {
                    completion();
                }
            }];
            return;
        }
        [self hbd_dismissViewControllerAnimated:animated completion:completion];
        return;
    }

    BOOL holdDismissVisibility = !suppressResult &&
        !HBDHasTransitioningInChain(presentedChain) &&
        !presenting.isBeingDismissed &&
        !presenting.isBeingPresented &&
        !self.isBeingDismissed &&
        !self.isBeingPresented;
    __block BOOL dismissHoldEnded = NO;
    dispatch_block_t endDismissHold = ^{
        if (!holdDismissVisibility || dismissHoldEnded) {
            return;
        }
        dismissHoldEnded = YES;
        HBDEndAwaitingDismissResult(presenting);
    };
    if (holdDismissVisibility) {
        HBDBeginAwaitingDismissResult(presenting);
    }

    [self hbd_dismissViewControllerAnimated:animated completion:^{
        BOOL dismissed = (presented.presentingViewController == nil);
        if (dismissed) {
            if (!suppressResult) {
                UIViewController *resultCarrier = [UIViewController hbd_resolveResultCarrier:presented];
                NSInteger requestCode = presented.hbd_requestCode;
                NSInteger resultCode = resultCarrier.hbd_resultCode;
                NSDictionary *resultData = resultCarrier.hbd_resultData;

                BOOL consumed = presented.hbd_presentingSceneId.length > 0 &&
                    [UIViewController hbd_dispatchResult:presenting
                                             requestCode:requestCode
                                              resultCode:resultCode
                                              resultData:resultData
                                                 sceneId:presented.hbd_presentingSceneId];
                if (!consumed) {
                    [presenting hbd_didReceiveResultCode:resultCode
                                              resultData:resultData
                                             requestCode:requestCode];
                }
            }

            [UIViewController hbd_markPresentedChainDestroyed:presentedChain];
        }

        endDismissHold();
        if (holdDismissVisibility ||
            (dismissed && !suppressResult && HBDIsManagedViewController(presented))) {
            [presenting hbd_syncVisibilityRecursively];
        }

        if (dismissed &&
            !suppressResult &&
            HBDIsManagedViewController(presented) &&
            HBDIsOverContextModal(presented)) {
            HBDViewController *revealed = [[HBDReactBridgeManager get] primaryViewControllerInHierarchy:presenting];
            if (revealed) {
                [[HBDOrientationCoordinator shared] applyOrientationForViewController:revealed];
            }
        }

        if (completion) {
            completion();
        }
    }];

    if (holdDismissVisibility &&
        !dismissHoldEnded &&
        presenting.transitionCoordinator == nil &&
        presented.presentingViewController != nil &&
        !HBDHasDismissingInChain(presentedChain)) {
        endDismissHold();
        [presenting hbd_syncVisibilityRecursively];
    }
}

+ (BOOL)hbd_dispatchResult:(UIViewController *)presenting
               requestCode:(NSInteger)requestCode
                resultCode:(NSInteger)resultCode
                resultData:(nullable NSDictionary *)resultData
                   sceneId:(NSString *)sceneId {
    if ([sceneId isEqualToString:presenting.hbd_sceneId]) {
        [presenting hbd_didReceiveResultCode:resultCode
                                  resultData:resultData
                                 requestCode:requestCode];
        return YES;
    }

    NSArray<UIViewController *> *children = presenting.childViewControllers;
    for (UIViewController *vc in children) {
        BOOL consumed = [self hbd_dispatchResult:vc
                                     requestCode:requestCode
                                      resultCode:resultCode
                                      resultData:resultData
                                         sceneId:sceneId];
        if (consumed) {
            return YES;
        }
    }

    return NO;
}

- (void)hbd_markDestroyedRecursively {
    [self hbd_markDestroyedRecursivelyWithVisited:[NSMutableSet set]];
}

- (void)hbd_markDestroyedRecursivelyWithVisited:(NSMutableSet<UIViewController *> *)visited {
    if ([visited containsObject:self]) {
        return;
    }
    [visited addObject:self];

    UIViewController *presented = self.presentedViewController;
    if (presented && presented != self) {
        [presented hbd_markDestroyedRecursivelyWithVisited:visited];
    }

    if ([self isKindOfClass:[HBDDrawerController class]]) {
        HBDDrawerController *drawer = (HBDDrawerController *)self;
        if (drawer.contentController) {
            [drawer.contentController hbd_markDestroyedRecursivelyWithVisited:visited];
        }
        if (drawer.menuController) {
            [drawer.menuController hbd_markDestroyedRecursivelyWithVisited:visited];
        }
    }

    for (UIViewController *child in [self.childViewControllers copy]) {
        [child hbd_markDestroyedRecursivelyWithVisited:visited];
    }

    if ([self isKindOfClass:[HBDViewController class]]) {
        [(HBDViewController *)self markSceneDestroyed];
    }
}

- (NSString *)hbd_sceneId {
    id obj = objc_getAssociatedObject(self, _cmd);
    if (!obj) {
        obj = [[NSUUID UUID] UUIDString];
        objc_setAssociatedObject(self, @selector(hbd_sceneId), obj, OBJC_ASSOCIATION_COPY_NONATOMIC);
    }
    return obj;
}

- (nullable NSString *)hbd_existingSceneId {
    return objc_getAssociatedObject(self, @selector(hbd_sceneId));
}

- (nullable NSString *)hbd_layout {
    return objc_getAssociatedObject(self, _cmd);
}

- (void)setHbd_layout:(nullable NSString *)layout {
    objc_setAssociatedObject(self, @selector(hbd_layout), layout, OBJC_ASSOCIATION_COPY_NONATOMIC);
}

- (UIBarStyle)hbd_barStyle {
    id obj = objc_getAssociatedObject(self, _cmd);
    if (obj) {
        return (UIBarStyle)[obj integerValue];
    }
    return [self hbd_globalStyle].statusBarStyle;
}

- (void)setHbd_barStyle:(UIBarStyle)hbd_barStyle {
    objc_setAssociatedObject(self, @selector(hbd_barStyle), @(hbd_barStyle), OBJC_ASSOCIATION_COPY_NONATOMIC);
}

- (BOOL)hbd_statusBarHidden {
    id obj = objc_getAssociatedObject(self, _cmd);
    return obj ? [obj boolValue] : NO;
}

- (void)setHbd_statusBarHidden:(BOOL)hidden {
    objc_setAssociatedObject(self, @selector(hbd_statusBarHidden), @(hidden), OBJC_ASSOCIATION_COPY_NONATOMIC);
}

- (BOOL)hbd_backInteractive {
    id obj = objc_getAssociatedObject(self, _cmd);
    return obj ? [obj boolValue] : YES;
}

- (void)setHbd_backInteractive:(BOOL)interactive {
    objc_setAssociatedObject(self, @selector(hbd_backInteractive), @(interactive), OBJC_ASSOCIATION_COPY_NONATOMIC);
}

- (BOOL)hbd_interceptBackPop {
    id obj = objc_getAssociatedObject(self, _cmd);
    return obj ? [obj boolValue] : NO;
}

- (void)setHbd_interceptBackPop:(BOOL)enabled {
    objc_setAssociatedObject(self, @selector(hbd_interceptBackPop), @(enabled), OBJC_ASSOCIATION_COPY_NONATOMIC);
}

- (BOOL)hbd_hasLocalResult {
    id obj = objc_getAssociatedObject(self, _cmd);
    return obj ? [obj boolValue] : NO;
}

- (void)setHbd_resultCode:(NSInteger)resultCode {
    objc_setAssociatedObject(self, @selector(hbd_hasLocalResult), @YES, OBJC_ASSOCIATION_COPY_NONATOMIC);
    objc_setAssociatedObject(self, @selector(hbd_resultCode), @(resultCode), OBJC_ASSOCIATION_COPY_NONATOMIC);
}

- (NSInteger)hbd_resultCode {
    NSNumber *code = objc_getAssociatedObject(self, _cmd);
    return [code integerValue];
}

- (void)setHbd_resultData:(NSDictionary *)data {
    objc_setAssociatedObject(self, @selector(hbd_hasLocalResult), @YES, OBJC_ASSOCIATION_COPY_NONATOMIC);
    objc_setAssociatedObject(self, @selector(hbd_resultData), data, OBJC_ASSOCIATION_COPY_NONATOMIC);
}

- (NSDictionary *)hbd_resultData {
    return objc_getAssociatedObject(self, _cmd);
}

- (void)setHbd_requestCode:(NSInteger)requestCode {
    objc_setAssociatedObject(self, @selector(hbd_requestCode), @(requestCode), OBJC_ASSOCIATION_COPY_NONATOMIC);
}

- (NSInteger)hbd_requestCode {
    NSNumber *code = objc_getAssociatedObject(self, _cmd);
    return [code integerValue];
}

- (void)hbd_setLocalResultCode:(NSInteger)resultCode resultData:(NSDictionary *)data {
    objc_setAssociatedObject(self, @selector(hbd_hasLocalResult), @YES, OBJC_ASSOCIATION_COPY_NONATOMIC);
    objc_setAssociatedObject(self, @selector(hbd_resultCode), @(resultCode), OBJC_ASSOCIATION_COPY_NONATOMIC);
    objc_setAssociatedObject(self, @selector(hbd_resultData), data, OBJC_ASSOCIATION_COPY_NONATOMIC);
}

- (void)hbd_restoreLocalResult:(BOOL)hasLocalResult resultCode:(NSInteger)resultCode resultData:(NSDictionary *)data {
    objc_setAssociatedObject(self, @selector(hbd_hasLocalResult), hasLocalResult ? @YES : nil, OBJC_ASSOCIATION_COPY_NONATOMIC);
    objc_setAssociatedObject(self, @selector(hbd_resultCode), hasLocalResult ? @(resultCode) : nil, OBJC_ASSOCIATION_COPY_NONATOMIC);
    objc_setAssociatedObject(self, @selector(hbd_resultData), hasLocalResult ? data : nil, OBJC_ASSOCIATION_COPY_NONATOMIC);
}

- (void)hbd_setResultCode:(NSInteger)resultCode resultData:(NSDictionary *)data {
    [self hbd_setLocalResultCode:resultCode resultData:data];
}

- (NSString *)hbd_presentingSceneId {
    return objc_getAssociatedObject(self, _cmd);
}

- (void)setHbd_presentingSceneId:(NSString *)presentingSceneId {
    objc_setAssociatedObject(self, @selector(hbd_presentingSceneId), presentingSceneId, OBJC_ASSOCIATION_COPY_NONATOMIC);
}

- (NSString *)hbd_pushCallerSceneId {
    return objc_getAssociatedObject(self, _cmd);
}

- (void)setHbd_pushCallerSceneId:(NSString *)pushCallerSceneId {
    objc_setAssociatedObject(self, @selector(hbd_pushCallerSceneId), pushCallerSceneId, OBJC_ASSOCIATION_COPY_NONATOMIC);
}

- (void)hbd_didReceiveResultCode:(NSInteger)resultCode resultData:(NSDictionary *)data requestCode:(NSInteger)requestCode {
    if ([self isKindOfClass:[UITabBarController class]]) {
        UIViewController *child = ((UITabBarController *)self).selectedViewController;
        [child hbd_didReceiveResultCode:resultCode resultData:data requestCode:requestCode];
        return;
    }

    if ([self isKindOfClass:[UINavigationController class]]) {
        UIViewController *child = ((UINavigationController *)self).topViewController;
        [child hbd_didReceiveResultCode:resultCode resultData:data requestCode:requestCode];
        return;
    }

    if ([self isKindOfClass:[HBDDrawerController class]]) {
        HBDDrawerController *drawer = (HBDDrawerController *)self;
        UIViewController *child = drawer.isMenuOpened ? drawer.menuController : drawer.contentController;
        [child hbd_didReceiveResultCode:resultCode resultData:data requestCode:requestCode];
        return;
    }

    if (![self isKindOfClass:[HBDViewController class]]) {
        HBDViewController *primary = [[HBDReactBridgeManager get] primaryViewControllerInHierarchy:self];
        if (primary && primary != self) {
            [primary hbd_didReceiveResultCode:resultCode resultData:data requestCode:requestCode];
            return;
        }
    }

    NSArray *children = self.childViewControllers;
    for (UIViewController *vc in children) {
        [vc hbd_didReceiveResultCode:resultCode resultData:data requestCode:requestCode];
    }
}

- (HBDDrawerController *)hbd_drawerController {
    UIViewController *vc = self;

    if ([vc isKindOfClass:[HBDDrawerController class]]) {
        return (HBDDrawerController *)vc;
    }

    UIViewController *parent = self.parentViewController;
    if (parent) {
        return [parent hbd_drawerController];
    }

    return nil;
}

- (NSString *)hbd_mode {
    UIViewController *current = self;
    while (current != nil) {
        if (current.modalPresentationStyle == UIModalPresentationOverFullScreen) {
            return @"modal";
        }
        current = current.parentViewController;
    }
    if (self.presentingViewController != nil) {
        return @"present";
    }
    return @"normal";
}

- (HBDGlobalStyle *)hbd_globalStyle {
    return [HBDGlobalStyle globalStyle];
}

@end
