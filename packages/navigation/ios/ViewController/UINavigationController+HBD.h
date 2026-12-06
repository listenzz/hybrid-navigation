#import <UIKit/UIKit.h>

@interface UINavigationController (HBD)

- (BOOL)hbd_redirectToViewController:(UIViewController *)controller animated:(BOOL)animated;

- (BOOL)hbd_redirectToViewController:(UIViewController *)controller target:(UIViewController *)target animated:(BOOL)animated;

@end
