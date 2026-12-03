#import "HBDNavigationController.h"

#import "HBDViewController.h"
#import "HBDNativeEvent.h"
#import "HBDOrientationCoordinator.h"
#import "HBDReactBridgeManager.h"

#import <React/RCTLog.h>
#import <React/RCTUtils.h>

@interface HBDNavigationController () <UINavigationControllerDelegate, UIGestureRecognizerDelegate>

@property(nonatomic, weak) UIViewController *poppingViewController;
@property(nonatomic, assign) NSInteger poppingRequestCode;
@property(nonatomic, strong) UIScreenEdgePanGestureRecognizer *navigationPopGestureRecognizer;

- (UIGestureRecognizer *)superInteractivePopGestureRecognizer;
- (void)handleNavigationTransition:(UIScreenEdgePanGestureRecognizer *)pan;
- (void)hideSystemNavigationBar;

@end

@protocol HBDNavigationTransitionProtocol <NSObject>

- (void)handleNavigationTransition:(UIScreenEdgePanGestureRecognizer *)pan;

@end

@implementation HBDNavigationController

- (void)dealloc {
    RCTLogInfo(@"[Navigation] %s", __FUNCTION__);
}

- (instancetype)initWithRootViewController:(UIViewController *)rootViewController {
    if (self = [super initWithNavigationBarClass:nil toolbarClass:nil]) {
        self.viewControllers = @[rootViewController];
    }
    return self;
}

- (UIGestureRecognizer *)interactivePopGestureRecognizer {
    return self.navigationPopGestureRecognizer;
}

- (UIGestureRecognizer *)superInteractivePopGestureRecognizer {
    return [super interactivePopGestureRecognizer];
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

    self.navigationPopGestureRecognizer = [[UIScreenEdgePanGestureRecognizer alloc] initWithTarget:self action:@selector(handleNavigationTransition:)];
    self.navigationPopGestureRecognizer.edges = UIRectEdgeLeft;
    self.navigationPopGestureRecognizer.delegate = self;
    [self.view addGestureRecognizer:self.navigationPopGestureRecognizer];
    [self superInteractivePopGestureRecognizer].enabled = NO;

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
    if (delegate == self || !self.navigationPopGestureRecognizer) {
        [super setDelegate:delegate];
    }
}

- (BOOL)gestureRecognizerShouldBegin:(UIGestureRecognizer *)gestureRecognizer {
    if (self.transitionCoordinator) {
        return NO;
    }

    if (self.viewControllers.count > 1) {
        UIViewController *topVC = self.topViewController;
        if ([topVC isKindOfClass:[HBDViewController class]] &&
            [[HBDOrientationCoordinator shared] resolvedOrientationForViewController:(HBDViewController *)topVC] == HBDScreenOrientationLandscape) {
            return NO;
        }
        if (topVC.hbd_beforeRemoveEnabled) {
            if ([HBDReactBridgeManager get].isReactModuleRegisterCompleted && topVC.hbd_sceneId.length > 0) {
                HBDNativeEvent *event = [HBDNativeEvent getInstance];
                if (event) {
                    [event emitOnBeforeRemoveRequest:@{
                        @"sceneId": topVC.hbd_sceneId,
                        @"action": @"back",
                    }];
                }
            }
            return NO;
        }
        return topVC.hbd_backInteractive;
    }
    return NO;
}

- (BOOL)gestureRecognizer:(UIGestureRecognizer *)gestureRecognizer shouldBeRequiredToFailByGestureRecognizer:(UIGestureRecognizer *)otherGestureRecognizer {
    if (gestureRecognizer == self.interactivePopGestureRecognizer) {
        return YES;
    }
    return NO;
}

- (void)handleNavigationTransition:(UIScreenEdgePanGestureRecognizer *)pan {
    id <HBDNavigationTransitionProtocol> target = (id <HBDNavigationTransitionProtocol>) [self superInteractivePopGestureRecognizer].delegate;
    if ([target respondsToSelector:@selector(handleNavigationTransition:)]) {
        [target handleNavigationTransition:pan];
    }
}

- (void)navigationController:(UINavigationController *)navigationController willShowViewController:(UIViewController *)viewController animated:(BOOL)animated {
    // 在转场动画开始前强制隐藏导航栏，防止第一次 push 时闪现系统返回按钮
    [self hideSystemNavigationBar];
}

- (void)navigationController:(UINavigationController *)navigationController didShowViewController:(UIViewController *)viewController animated:(BOOL)animated {
    [self hideSystemNavigationBar];

    UIViewController *poppingVC = self.poppingViewController;
    NSInteger requestCode = self.poppingRequestCode;
    if (poppingVC && poppingVC != viewController) {
        [viewController hbd_didReceiveResultCode:poppingVC.hbd_resultCode resultData:poppingVC.hbd_resultData requestCode:requestCode];
    }

    self.poppingViewController = nil;
    self.poppingRequestCode = 0;
}

- (UIViewController *)popViewControllerAnimated:(BOOL)animated {
    if (self.childViewControllers.count > 1) {
        self.poppingViewController = self.topViewController;
        self.poppingRequestCode = self.topViewController.hbd_requestCode;
    }

    return [super popViewControllerAnimated:animated];
}

- (NSArray<UIViewController *> *)popToViewController:(UIViewController *)viewController animated:(BOOL)animated {
    if (self.childViewControllers.count > 1) {
        self.poppingViewController = self.topViewController;
        NSUInteger targetIndex = [self.childViewControllers indexOfObject:viewController];
        if (targetIndex != NSNotFound && targetIndex + 1 < self.childViewControllers.count) {
            self.poppingRequestCode = self.childViewControllers[targetIndex + 1].hbd_requestCode;
        } else {
            self.poppingRequestCode = self.topViewController.hbd_requestCode;
        }
    }

    return [super popToViewController:viewController animated:animated];
}

- (NSArray<UIViewController *> *)popToRootViewControllerAnimated:(BOOL)animated {
    if (self.childViewControllers.count > 1) {
        self.poppingViewController = self.topViewController;
        self.poppingRequestCode = self.childViewControllers[1].hbd_requestCode;
    }

    return [super popToRootViewControllerAnimated:animated];
}

@end
