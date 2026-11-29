#import <UIKit/UIKit.h>

@class HBDGlobalStyle;

@interface HBDTabBarController : UITabBarController

- (void)applyGlobalStyle:(HBDGlobalStyle *)style;

- (void)updateTabBar:(NSDictionary *)options;

- (void)setTabItem:(NSArray<NSDictionary *> *)options;

@end
