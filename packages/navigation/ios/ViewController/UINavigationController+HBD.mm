#import "UINavigationController+HBD.h"

#import <React/RCTLog.h>

@implementation UINavigationController (HBD)

- (BOOL)hbd_redirectToViewController:(UIViewController *)controller animated:(BOOL)animated {
    return [self hbd_redirectToViewController:controller target:self.topViewController animated:animated];
}

- (BOOL)hbd_redirectToViewController:(UIViewController *)controller target:(UIViewController *)target animated:(BOOL)animated {
    NSMutableArray<UIViewController *> *children = [self.viewControllers mutableCopy];
    if (children.count == 0) {
        RCTLogWarn(@"[Navigation] redirectTo failed because the navigation stack is empty.");
        return NO;
    }
    NSUInteger index = target ? [children indexOfObject:target] : NSNotFound;
    if (index == NSNotFound) {
        RCTLogWarn(@"[Navigation] redirectTo target is not a direct child of the navigation stack. Falling back to push.");
        [self pushViewController:controller animated:animated];
        return YES;
    }

    [children removeObjectsInRange:NSMakeRange(index, children.count - index)];
    [children addObject:controller];
    [self setViewControllers:children animated:animated];
    return YES;
}

@end
