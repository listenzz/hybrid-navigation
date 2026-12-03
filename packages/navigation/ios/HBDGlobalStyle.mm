#import "HBDGlobalStyle.h"

#import "HBDReactBridgeManager.h"
#import "HBDUtils.h"

@interface HBDGlobalStyle ()

@property(nonatomic, copy, readonly) NSDictionary *options;
@property(nonatomic, assign, readwrite) UIBarStyle statusBarStyle;

@property(nonatomic, strong, readwrite) UIColor *tabBarBackgroundColor;
@property(nonatomic, strong, readwrite, nullable) UIImage *tabBarShadowImage;
@property(nonatomic, strong, readwrite) UIColor *tabBarItemSelectedColor;
@property(nonatomic, strong, readwrite) UIColor *tabBarItemNormalColor;
@property(nonatomic, strong, readwrite) UIColor *tabBarBadgeColor;
@property(nonatomic, assign, readwrite) HBDScreenOrientation defaultOrientation;

@end

@implementation HBDGlobalStyle

+ (void)createWithOptions:(NSDictionary *)options {
    HBDGlobalStyle *style = [[HBDGlobalStyle alloc] initWithOptions:options];
    [HBDReactBridgeManager get].globalStyle = style;
}

+ (HBDGlobalStyle *)globalStyle {
    return [HBDReactBridgeManager get].globalStyle;
}

- (instancetype)initWithOptions:(NSDictionary *)options {
    if (self = [super init]) {
        _options = options ? [options copy] : @{};
        HBDScreenOrientation parsedOrientation = HBDScreenOrientationFromString(_options[@"orientation"]);
        _defaultOrientation = parsedOrientation != HBDScreenOrientationUnspecified ? parsedOrientation : HBDScreenOrientationPortrait;

        NSString *screenBackgroundColor = _options[@"screenBackgroundColor"];
        if (screenBackgroundColor) {
            _screenBackgroundColor = [HBDUtils colorWithHexString:screenBackgroundColor];
        } else {
            _screenBackgroundColor = UIColor.whiteColor;
        }

        id injectInitialMetrics = _options[@"injectInitialMetrics"];
        _injectInitialMetrics = [injectInitialMetrics isKindOfClass:[NSNumber class]] ? [injectInitialMetrics boolValue] : NO;

        id prewarmPush = _options[@"prewarmPush"];
        _prewarmPush = [prewarmPush isKindOfClass:[NSNumber class]] ? [prewarmPush boolValue] : NO;

        NSString *statusBarStyle = _options[@"statusBarStyle"];
        if (statusBarStyle && [statusBarStyle isEqualToString:@"light-content"]) {
            _statusBarStyle = UIBarStyleBlack;
        } else {
            _statusBarStyle = UIBarStyleDefault;
        }

        NSString *tabBarBackgroundColor = _options[@"tabBarBackgroundColor"];
        if (!tabBarBackgroundColor) {
            tabBarBackgroundColor = @"#FFFFFF";
        }
        self.tabBarBackgroundColor = [HBDUtils colorWithHexString:tabBarBackgroundColor];

        NSDictionary *tabBarShadowImage = _options[@"tabBarShadowImage"];
        if ([tabBarShadowImage isKindOfClass:[NSDictionary class]]) {
            UIImage *image = [UIImage new];
            NSDictionary *imageItem = tabBarShadowImage[@"image"];
            NSString *color = tabBarShadowImage[@"color"];
            if ([imageItem isKindOfClass:[NSDictionary class]]) {
                image = [HBDUtils UIImage:imageItem];
            } else if ([color isKindOfClass:[NSString class]]) {
                image = [HBDUtils imageWithColor:[HBDUtils colorWithHexString:color]];
            }
            self.tabBarShadowImage = image;
        }

        NSString *tabBarItemSelectedColor = _options[@"tabBarItemSelectedColor"];
        NSString *tabBarItemNormalColor = _options[@"tabBarItemNormalColor"];
        if (!tabBarItemSelectedColor) {
            tabBarItemSelectedColor = @"#FF5722";
        }
        if (!tabBarItemNormalColor) {
            tabBarItemNormalColor = @"#666666";
        }
        self.tabBarItemSelectedColor = [HBDUtils colorWithHexString:tabBarItemSelectedColor];
        self.tabBarItemNormalColor = [HBDUtils colorWithHexString:tabBarItemNormalColor];

        NSString *tabBarBadgeColor = _options[@"tabBarBadgeColor"];
        if (!tabBarBadgeColor) {
            tabBarBadgeColor = @"#FF3B30";
        }
        self.tabBarBadgeColor = [HBDUtils colorWithHexString:tabBarBadgeColor];
    }
    return self;
}

- (void)applyToTabBar:(UITabBar *)tabBar {
    if (!tabBar) {
        return;
    }
    UITabBarItemAppearance *tabBarItem = [UITabBarItemAppearance new];
    tabBarItem.normal.titleTextAttributes = @{
        NSForegroundColorAttributeName: self.tabBarItemNormalColor,
    };
    tabBarItem.normal.iconColor = self.tabBarItemNormalColor;
    tabBarItem.selected.titleTextAttributes = @{
        NSForegroundColorAttributeName: self.tabBarItemSelectedColor,
    };
    tabBarItem.selected.iconColor = self.tabBarItemSelectedColor;

    UITabBarAppearance *tabBarAppearance = [UITabBarAppearance new];
    [tabBarAppearance configureWithDefaultBackground];

    tabBarAppearance.shadowImage = self.tabBarShadowImage;
    tabBarAppearance.stackedLayoutAppearance = tabBarItem;

    tabBar.scrollEdgeAppearance = tabBarAppearance;
    tabBar.standardAppearance = tabBarAppearance;

    if (self.tabBarBackgroundColor) {
        if (@available(iOS 26.0, *)) {
            //
        } else {
            tabBar.standardAppearance.backgroundImage = [HBDUtils imageWithColor:self.tabBarBackgroundColor];
            tabBar.scrollEdgeAppearance.backgroundImage = [HBDUtils imageWithColor:self.tabBarBackgroundColor];
        }
    }

    if (self.tabBarShadowImage) {
        [tabBar setShadowImage:self.tabBarShadowImage];
    }
}

@end
