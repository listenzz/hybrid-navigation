#import <UIKit/UIKit.h>
#import "HBDOrientationCoordinator.h"

NS_ASSUME_NONNULL_BEGIN

@interface HBDGlobalStyle : NSObject

+ (void)createWithOptions:(nullable NSDictionary *)options;

+ (HBDGlobalStyle *)globalStyle;

@property(nonatomic, strong, readonly) UIColor *screenBackgroundColor;
@property(nonatomic, assign, readonly) BOOL injectInitialMetrics;
@property(nonatomic, assign, readonly) BOOL prewarmPush;
@property(nonatomic, assign, readonly) UIBarStyle statusBarStyle;
@property(nonatomic, strong, readonly) UIColor *tabBarBackgroundColor;
@property(nonatomic, strong, readonly, nullable) UIImage *tabBarShadowImage;
@property(nonatomic, strong, readonly) UIColor *tabBarItemSelectedColor;
@property(nonatomic, strong, readonly) UIColor *tabBarItemNormalColor;
@property(nonatomic, strong, readonly) UIColor *tabBarBadgeColor;
@property(nonatomic, assign, readonly) HBDScreenOrientation defaultOrientation;

- (instancetype)initWithOptions:(nullable NSDictionary *)options;
- (void)applyToTabBar:(UITabBar *)tabBar;

@end

NS_ASSUME_NONNULL_END
