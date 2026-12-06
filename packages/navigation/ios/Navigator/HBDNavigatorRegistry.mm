#import "HBDNavigatorRegistry.h"

#import "HBDScreenNavigator.h"
#import "HBDStackNavigator.h"
#import "HBDTabNavigator.h"
#import "HBDDrawerNavigator.h"
#import "UIViewController+HBD.h"

#import <React/RCTLog.h>

@interface HBDNavigatorRegistry ()

@property(nonatomic, strong) NSMutableArray<NSString *> *layouts;
@property(nonatomic, strong) NSMutableArray<id <HBDNavigator>> *navigators;
@property(nonatomic, strong) NSMutableDictionary<NSString *, id <HBDNavigator>> *actionNavigatorPairs;
@property(nonatomic, strong) NSMutableDictionary<NSString *, id <HBDNavigator>> *layoutNavigatorPairs;

@end

@implementation HBDNavigatorRegistry

- (instancetype)init {
    if (self = [super init]) {
        _layouts = [NSMutableArray new];
        _navigators = [NSMutableArray new];
        _actionNavigatorPairs = [NSMutableDictionary new];
        _layoutNavigatorPairs = [NSMutableDictionary new];
    }

    [self registerNavigator:[HBDStackNavigator new]];
    [self registerNavigator:[HBDScreenNavigator new]];
    [self registerNavigator:[HBDTabNavigator new]];
    [self registerNavigator:[HBDDrawerNavigator new]];

    return self;
}

- (void)registerNavigator:(id <HBDNavigator>)navigator {
    for (NSString *action in [navigator supportActions]) {
        id <HBDNavigator> duplicated = self.actionNavigatorPairs[action];
        if (duplicated) {
            RCTLogError(@"[Navigation] The action %@ that %@ wants to register has been registered by %@", action, [navigator class], [duplicated class]);
        }
        self.actionNavigatorPairs[action] = navigator;
    }

    NSString *layout = [navigator name];
    if (![self.layouts containsObject:layout]) {
        [self.layouts addObject:layout];
    }

    id <HBDNavigator> duplicatedLayout = self.layoutNavigatorPairs[layout];
    if (duplicatedLayout) {
        RCTLogError(@"[Navigation] The layout %@ that %@ wants to register has been registered by %@", layout, [navigator class], [duplicatedLayout class]);
        [self.navigators removeObject:duplicatedLayout];
    }
    self.layoutNavigatorPairs[layout] = navigator;

    [self.navigators addObject:navigator];
}

- (id <HBDNavigator>)navigatorForAction:(NSString *)action {
    return self.actionNavigatorPairs[action];
}

- (id <HBDNavigator>)navigatorForLayout:(NSString *)layout {
    return self.layoutNavigatorPairs[layout];
}

- (NSString *)layoutForViewController:(UIViewController *)vc {
    if (!vc) {
        return nil;
    }
    NSString *tagged = vc.hbd_layout;
    if (tagged.length > 0 && self.layoutNavigatorPairs[tagged] != nil) {
        return tagged;
    }

    for (NSInteger i = (NSInteger)self.navigators.count - 1; i >= 0; i--) {
        id<HBDNavigator> navigator = self.navigators[(NSUInteger)i];
        if ([navigator respondsToSelector:@selector(handlesViewController:)] && [navigator handlesViewController:vc]) {
            NSString *matched = [navigator name];
            if (matched.length > 0) {
                return matched;
            }
        }
    }

    return nil;
}

- (void)setLayout:(NSString *)layout forViewController:(UIViewController *)vc {
    vc.hbd_layout = layout;
}

- (NSArray<NSString *> *)allLayouts {
    return [self.layouts copy];
}

- (NSArray<id<HBDNavigator>> *)allNavigators {
    return [self.navigators copy];
}

@end
