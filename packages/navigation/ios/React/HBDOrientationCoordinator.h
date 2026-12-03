#import <UIKit/UIKit.h>

@class HBDViewController;

NS_ASSUME_NONNULL_BEGIN

typedef NS_ENUM(NSInteger, HBDScreenOrientation) {
    HBDScreenOrientationUnspecified = 0,
    HBDScreenOrientationPortrait,
    HBDScreenOrientationLandscape,
    HBDScreenOrientationAuto,
};

FOUNDATION_EXPORT HBDScreenOrientation HBDScreenOrientationFromString(NSString * _Nullable value);

@interface HBDOrientationCoordinator : NSObject

+ (instancetype)shared;

- (UIInterfaceOrientationMask)supportedInterfaceOrientationsForWindow:(nullable UIWindow *)window;
- (HBDScreenOrientation)resolvedOrientationForViewController:(HBDViewController *)viewController;
- (nullable UIWindow *)windowForViewController:(UIViewController *)viewController;
- (BOOL)isWindowOrientationCompatibleForViewController:(HBDViewController *)viewController window:(UIWindow *)window;
- (void)applyOrientationForViewController:(HBDViewController *)viewController;
- (void)sceneOptionsDidUpdate:(HBDViewController *)viewController;

@end

NS_ASSUME_NONNULL_END
