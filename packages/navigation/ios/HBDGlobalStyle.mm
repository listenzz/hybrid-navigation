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
        _options = [options isKindOfClass:[NSDictionary class]] ? [options copy] : @{};
        HBDScreenOrientation parsedOrientation = HBDScreenOrientationFromString(_options[@"orientation"]);
        _defaultOrientation = parsedOrientation != HBDScreenOrientationUnspecified ? parsedOrientation : HBDScreenOrientationPortrait;

        NSString *screenBackgroundColor = [_options[@"screenBackgroundColor"] isKindOfClass:[NSString class]] ? _options[@"screenBackgroundColor"] : nil;
        _screenBackgroundColor = (screenBackgroundColor ? [HBDUtils colorWithHexString:screenBackgroundColor] : nil) ?: UIColor.whiteColor;

        id injectInitialMetrics = _options[@"injectInitialMetrics"];
        _injectInitialMetrics = [injectInitialMetrics isKindOfClass:[NSNumber class]] ? [injectInitialMetrics boolValue] : NO;

        NSString *statusBarStyle = [_options[@"statusBarStyle"] isKindOfClass:[NSString class]] ? _options[@"statusBarStyle"] : nil;
        if ([statusBarStyle isEqualToString:@"light-content"]) {
            _statusBarStyle = UIBarStyleBlack;
        } else {
            _statusBarStyle = UIBarStyleDefault;
        }

        NSString *tabBarBackgroundColor = [_options[@"tabBarBackgroundColor"] isKindOfClass:[NSString class]] ? _options[@"tabBarBackgroundColor"] : nil;
        self.tabBarBackgroundColor = (tabBarBackgroundColor ? [HBDUtils colorWithHexString:tabBarBackgroundColor] : nil) ?: UIColor.whiteColor;

        NSDictionary *tabBarShadowImage = _options[@"tabBarShadowImage"];
        if ([tabBarShadowImage isKindOfClass:[NSDictionary class]]) {
            UIImage *image = [UIImage new];
            NSDictionary *imageItem = tabBarShadowImage[@"image"];
            NSString *color = tabBarShadowImage[@"color"];
            if ([imageItem isKindOfClass:[NSDictionary class]]) {
                image = [HBDUtils UIImage:imageItem] ?: [UIImage new];
            } else if ([color isKindOfClass:[NSString class]]) {
                UIColor *parsed = [HBDUtils colorWithHexString:color];
                if (parsed) {
                    image = [HBDUtils imageWithColor:parsed];
                }
            }
            self.tabBarShadowImage = image;
        }

        NSString *tabBarItemSelectedColor = [_options[@"tabBarItemSelectedColor"] isKindOfClass:[NSString class]] ? _options[@"tabBarItemSelectedColor"] : nil;
        NSString *tabBarItemNormalColor = [_options[@"tabBarItemNormalColor"] isKindOfClass:[NSString class]] ? _options[@"tabBarItemNormalColor"] : nil;
        self.tabBarItemSelectedColor = (tabBarItemSelectedColor ? [HBDUtils colorWithHexString:tabBarItemSelectedColor] : nil)
            ?: [HBDUtils colorWithHexString:@"#FF5722"];
        self.tabBarItemNormalColor = (tabBarItemNormalColor ? [HBDUtils colorWithHexString:tabBarItemNormalColor] : nil)
            ?: [HBDUtils colorWithHexString:@"#666666"];

        NSString *tabBarBadgeColor = [_options[@"tabBarBadgeColor"] isKindOfClass:[NSString class]] ? _options[@"tabBarBadgeColor"] : nil;
        self.tabBarBadgeColor = (tabBarBadgeColor ? [HBDUtils colorWithHexString:tabBarBadgeColor] : nil)
            ?: [HBDUtils colorWithHexString:@"#FF3B30"];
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
    tabBarAppearance.inlineLayoutAppearance = tabBarItem;
    tabBarAppearance.compactInlineLayoutAppearance = tabBarItem;

    if (self.tabBarBackgroundColor) {
        if (@available(iOS 26.0, *)) {
            //
        } else {
            tabBarAppearance.backgroundImage = [HBDUtils imageWithColor:self.tabBarBackgroundColor];
        }
    }

    tabBar.standardAppearance = tabBarAppearance;
    tabBar.scrollEdgeAppearance = tabBarAppearance;

    if (self.tabBarShadowImage) {
        [tabBar setShadowImage:self.tabBarShadowImage];
    }
}

@end
