#import <UIKit/UIKit.h>

@interface UINavigationController (HBD)

- (void)hbd_redirectToViewController:(UIViewController *)controller animated:(BOOL)animated;

- (void)hbd_redirectToViewController:(UIViewController *)controller target:(UIViewController *)target animated:(BOOL)animated;

@end
