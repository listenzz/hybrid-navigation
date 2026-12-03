#import "UIViewController+HBD.h"

#import "HBDGlobalStyle.h"
#import "HBDNavigationController.h"
#import "HBDReactBridgeManager.h"
#import "HBDReactViewController.h"
#import "HBDTabBarController.h"
#import "HBDUtils.h"
#import <objc/runtime.h>

#import <React/RCTLog.h>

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
    return objc_getAssociatedObject(vc, @selector(hbd_presentingSceneId)) != nil;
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
    if ((HBDIsManagedViewController(self) || HBDIsManagedViewController(viewController)) &&
        viewController.hbd_presentingSceneId.length == 0) {
        viewController.hbd_presentingSceneId = self.hbd_sceneId;
    }
    [self hbd_presentViewController:viewController animated:animated completion:completion];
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

- (void)hbd_dismissViewControllerAnimated:(BOOL)animated completion:(void (^)(void))completion {
    UIViewController *presented = self.presentedViewController;
    UIViewController *presenting = presented.presentingViewController;
    if (!presented) {
        presenting = self.presentingViewController;
        presented = presenting.presentedViewController;
    }

    BOOL shouldDispatchResult = presented != nil &&
        presenting != nil &&
        ![presented isKindOfClass:[UIAlertController class]] &&
        (HBDIsManagedViewController(presented) || presented.hbd_requestCode != 0);

    if (!shouldDispatchResult) {
        [self hbd_dismissViewControllerAnimated:animated completion:completion];
        return;
    }

    [self hbd_dismissViewControllerAnimated:animated completion:^{
        if (completion) {
            completion();
        }

        if (presented.presentingViewController != nil) {
            return;
        }

        BOOL consumed = presented.hbd_presentingSceneId.length > 0 &&
            [UIViewController hbd_dispatchResult:presenting presented:presented sceneId:presented.hbd_presentingSceneId];
        if (!consumed) {
            [presenting hbd_didReceiveResultCode:presented.hbd_resultCode
                                      resultData:presented.hbd_resultData
                                     requestCode:presented.hbd_requestCode];
        }
    }];
}

+ (BOOL)hbd_dispatchResult:(UIViewController *)presenting presented:(UIViewController *)presented sceneId:(NSString *)sceneId {
    if ([sceneId isEqualToString:presenting.hbd_sceneId]) {
        [presenting hbd_didReceiveResultCode:presented.hbd_resultCode
                                  resultData:presented.hbd_resultData
                                 requestCode:presented.hbd_requestCode];
        return YES;
    }

    NSArray<UIViewController *> *children = presenting.childViewControllers;
    for (UIViewController *vc in children) {
        BOOL consumed = [self hbd_dispatchResult:vc presented:presented sceneId:sceneId];
        if (consumed) {
            return YES;
        }
    }

    return NO;
}

- (NSString *)hbd_sceneId {
    id obj = objc_getAssociatedObject(self, _cmd);
    if (!obj) {
        obj = [[NSUUID UUID] UUIDString];
        objc_setAssociatedObject(self, @selector(hbd_sceneId), obj, OBJC_ASSOCIATION_COPY_NONATOMIC);
    }
    return obj;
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

- (BOOL)hbd_beforeRemoveEnabled {
    id obj = objc_getAssociatedObject(self, _cmd);
    return obj ? [obj boolValue] : NO;
}

- (void)setHbd_beforeRemoveEnabled:(BOOL)enabled {
    objc_setAssociatedObject(self, @selector(hbd_beforeRemoveEnabled), @(enabled), OBJC_ASSOCIATION_COPY_NONATOMIC);
}

- (void)setHbd_resultCode:(NSInteger)resultCode {
    UIViewController *presenting = self.presentingViewController;
    if (presenting) {
        objc_setAssociatedObject(presenting.presentedViewController, @selector(hbd_resultCode), @(resultCode), OBJC_ASSOCIATION_COPY_NONATOMIC);
    }
    objc_setAssociatedObject(self, @selector(hbd_resultCode), @(resultCode), OBJC_ASSOCIATION_COPY_NONATOMIC);
}

- (NSInteger)hbd_resultCode {
    NSNumber *code = objc_getAssociatedObject(self, _cmd);
    return [code integerValue];
}

- (void)setHbd_resultData:(NSDictionary *)data {
    UIViewController *presenting = self.presentingViewController;
    if (presenting) {
        objc_setAssociatedObject(presenting.presentedViewController, @selector(hbd_resultData), data, OBJC_ASSOCIATION_COPY_NONATOMIC);
    }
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
    objc_setAssociatedObject(self, @selector(hbd_resultCode), @(resultCode), OBJC_ASSOCIATION_COPY_NONATOMIC);
    objc_setAssociatedObject(self, @selector(hbd_resultData), data, OBJC_ASSOCIATION_COPY_NONATOMIC);
}

- (void)hbd_setResultCode:(NSInteger)resultCode resultData:(NSDictionary *)data {
    self.hbd_resultCode = resultCode;
    self.hbd_resultData = data;
}

- (NSString *)hbd_presentingSceneId {
    return objc_getAssociatedObject(self, _cmd);
}

- (void)setHbd_presentingSceneId:(NSString *)presentingSceneId {
    objc_setAssociatedObject(self, @selector(hbd_presentingSceneId), presentingSceneId, OBJC_ASSOCIATION_COPY_NONATOMIC);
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
        UIViewController *child = ((HBDDrawerController *)self).contentController;
        [child hbd_didReceiveResultCode:resultCode resultData:data requestCode:requestCode];
        return;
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
    if (self.modalPresentationStyle == UIModalPresentationOverFullScreen) {
        return @"modal";
    } else if (self.presentingViewController != nil) {
        return @"present";
    } else {
        return @"normal";
    }
}

- (HBDGlobalStyle *)hbd_globalStyle {
    return [HBDGlobalStyle globalStyle];
}

@end
