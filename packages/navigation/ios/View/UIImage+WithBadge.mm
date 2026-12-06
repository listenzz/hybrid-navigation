#import "UIImage+WithBadge.h"

@implementation UIImage (HBDWithBadge)

- (UIImage *)hbd_withIconColor:(UIColor *)iconColor badgeColor:(UIColor *)badgeColor {
	CGSize imageSize = self.size;

	UIGraphicsImageRenderer *render = [[UIGraphicsImageRenderer alloc] initWithSize:imageSize];

	UIImage *resultImage = [render imageWithActions:^(UIGraphicsImageRendererContext * _Nonnull rendererContext) {
		if (iconColor) {
			UIImage *iconTintedImage = [self imageWithRenderingMode:UIImageRenderingModeAlwaysTemplate];
			[iconColor set];
			[iconTintedImage drawAtPoint:CGPointZero];
		} else {
			[self drawAtPoint:CGPointZero];
		}

		if (badgeColor && CGColorGetAlpha(badgeColor.CGColor) > 0) {
			CGSize badgeSize = CGSizeMake(8, 8);
			CGPoint badgeOrigin = CGPointMake(imageSize.width - badgeSize.width, 0);
			CGRect badgeRect = CGRectMake(badgeOrigin.x, badgeOrigin.y, badgeSize.width, badgeSize.height);

			UIBezierPath *badgePath = [UIBezierPath bezierPathWithOvalInRect:badgeRect];
			[badgeColor setFill];
			[badgePath fill];
		}
	}];

	return [resultImage imageWithRenderingMode:UIImageRenderingModeAlwaysOriginal];
}

- (UIImage *)hbd_withIconColor:(UIColor *)iconColor {
	return [self hbd_withIconColor:iconColor badgeColor:[UITabBarItem appearance].badgeColor];
}

@end
