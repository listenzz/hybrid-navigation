#import <UIKit/UIKit.h>

NS_ASSUME_NONNULL_BEGIN

@interface UIImage (HBDWithBadge)

- (UIImage *)hbd_withIconColor:(nullable UIColor *)iconColor;

- (UIImage *)hbd_withIconColor:(nullable UIColor *)iconColor badgeColor:(nullable UIColor *)badgeColor;

@end

NS_ASSUME_NONNULL_END
