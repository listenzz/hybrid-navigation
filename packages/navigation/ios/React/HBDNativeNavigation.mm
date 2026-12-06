#import "HBDNativeNavigation.h"

#import "HBDGlobalStyle.h"
#import "HBDReactBridgeManager.h"
#import "HBDReactViewController.h"
#import "HBDTabBarController.h"

#import <React/RCTLog.h>
#import <ReactCommon/RCTTurboModule.h>

@interface HBDNativeNavigation ()

@property(nonatomic, strong, readonly) HBDReactBridgeManager *bridgeManager;

@end

@implementation HBDNativeNavigation

+ (NSString *)moduleName {
	return @"HBDNativeNavigation";
}

+ (BOOL)requiresMainQueueSetup {
	return YES;
}

- (dispatch_queue_t)methodQueue {
	return dispatch_get_main_queue();
}

- (instancetype)init {
	if (self = [super init]) {
		_bridgeManager = [HBDReactBridgeManager get];
	}
	return self;
}

- (void)initialize {
	RCTLogInfo(@"[Navigation] HBDNativeNavigation#initialize");
	[self.bridgeManager bindNavigationModule:self];
}

- (void)invalidate {
	RCTLogInfo(@"[Navigation] HBDNativeNavigation#invalidate");
	[NSObject cancelPreviousPerformRequestsWithTarget:self];
	[self.bridgeManager invalidateForModule:self];
}

- (std::shared_ptr<facebook::react::TurboModule>)getTurboModule:(const facebook::react::ObjCTurboModule::InitParams &)params {
	return std::make_shared<facebook::react::NativeNavigationSpecJSI>(params);
}

- (nonnull facebook::react::ModuleConstants<JS::NativeNavigation::Constants::Builder>)constantsToExport {
	JS::NativeNavigation::Constants::Builder::Input input = {
		HBDResultOK,
		HBDResultCancel
	};
	return facebook::react::typedConstants<JS::NativeNavigation::Constants::Builder>(std::move(input));
}

- (nonnull facebook::react::ModuleConstants<JS::NativeNavigation::Constants::Builder>)getConstants {
	return [self constantsToExport];
}

- (void)startRegisterReactComponent {
	[self.bridgeManager bindNavigationModule:self];
	[self.bridgeManager startRegisterReactModule];
}

- (void)endRegisterReactComponent {
	[self.bridgeManager endRegisterReactModule];
}

- (void)registerReactComponent:(nonnull NSString *)appKey options:(nonnull NSDictionary *)options {
	[self.bridgeManager registerReactModule:appKey options:options];
}

- (void)signalFirstRenderComplete:(nonnull NSString *)sceneId {
	UIViewController *vc = [self.bridgeManager viewControllerBySceneId:sceneId];
	if ([vc isKindOfClass:[HBDReactViewController class]]) {
		[(HBDReactViewController *)vc signalFirstRenderComplete];
	}
}

- (void)currentTab:(nonnull NSString *)sceneId resolve:(nonnull RCTPromiseResolveBlock)resolve reject:(nonnull RCTPromiseRejectBlock)reject {
	[self.bridgeManager runWhenViewHierarchyReady:^{
		UIViewController *vc = [self.bridgeManager viewControllerBySceneId:sceneId];
		UITabBarController *tabs = [self tabBarControllerWithViewController:vc];
		if (tabs) {
			resolve(@(tabs.selectedIndex));
		} else {
			resolve(@(-1));
		}
	} onCancelled:^{
		resolve(@(-1));
	}];
}

- (nullable NSString *)resolvedPresentingSceneIdForViewController:(UIViewController *)vc {
	for (UIViewController *current = vc; current != nil; current = current.parentViewController) {
		if (current.hbd_presentingSceneId.length > 0) {
			return current.hbd_presentingSceneId;
		}
	}
	return nil;
}

- (nullable NSDictionary *)routeDictionaryForViewController:(nullable HBDViewController *)current {
	if (!current) {
		return nil;
	}
	return @{
		@"moduleName": RCTNullIfNil(current.moduleName),
		@"sceneId": current.hbd_sceneId,
		@"presentingId": RCTNullIfNil([self resolvedPresentingSceneIdForViewController:current]),
		@"mode": [current hbd_mode],
	};
}

- (void)currentRoute:(nonnull RCTPromiseResolveBlock)resolve reject:(nonnull RCTPromiseRejectBlock)reject {
	[self.bridgeManager runWhenViewHierarchyReady:^{
		HBDViewController *current = [self.bridgeManager primaryViewController];
		NSDictionary *route = [self routeDictionaryForViewController:current];
		if (route) {
			resolve(route);
		} else {
			RCTLogWarn(@"[Navigation] Can't find primaryViewController for currentRoute.");
			resolve(nil);
		}
	} onCancelled:^{
		resolve(nil);
	}];
}

- (void)navigationSnapshot:(nonnull RCTPromiseResolveBlock)resolve reject:(nonnull RCTPromiseRejectBlock)reject {
	[self.bridgeManager runWhenViewHierarchyReady:^{
		HBDViewController *current = [self.bridgeManager primaryViewController];
		NSDictionary *route = [self routeDictionaryForViewController:current];
		NSArray *layers = [self.bridgeManager routeGraph] ?: @[];
		resolve(@{
			@"rootGeneration": @(self.bridgeManager.rootGeneration),
			@"currentRoute": route ?: [NSNull null],
			@"layers": layers,
		});
	} onCancelled:^{
		resolve(@{
			@"rootGeneration": @(self.bridgeManager.rootGeneration),
			@"currentRoute": [NSNull null],
			@"layers": @[],
		});
	}];
}

- (void)findSceneIdByModuleName:(nonnull NSString *)moduleName resolve:(nonnull RCTPromiseResolveBlock)resolve reject:(nonnull RCTPromiseRejectBlock)reject {
	[self.bridgeManager runWhenViewHierarchyReady:^{
		NSString *sceneId = [self.bridgeManager findSceneIdByModuleName:moduleName];
		if (sceneId == nil) {
			RCTLogInfo(@"[Navigation] Can't find sceneId by : %@", moduleName);
			resolve(nil);
			return;
		}

		RCTLogInfo(@"[Navigation] The sceneId found by %@ : %@", moduleName, sceneId);
		resolve(sceneId);
	} onCancelled:^{
		resolve(nil);
	}];
}

- (void)isStackRoot:(nonnull NSString *)sceneId resolve:(nonnull RCTPromiseResolveBlock)resolve reject:(nonnull RCTPromiseRejectBlock)reject {
	[self.bridgeManager runWhenViewHierarchyReady:^{
		UIViewController *vc = [self.bridgeManager viewControllerBySceneId:sceneId];
		if (!vc) {
			resolve(@NO);
			return;
		}

		UINavigationController *nav = vc.navigationController;
		if (!nav) {
			resolve(@NO);
			return;
		}

		NSArray *children = nav.childViewControllers;
		if (children.count == 0) {
			resolve(@NO);
			return;
		}

		UIViewController *root = children[0];
		if ([self viewController:vc hasAncestorOrSelf:root]) {
			resolve(@YES);
			return;
		}

		resolve(@NO);
	} onCancelled:^{
		resolve(@NO);
	}];
}

- (BOOL)viewController:(UIViewController *)viewController hasAncestorOrSelf:(UIViewController *)ancestor {
	if (!viewController || !ancestor) {
		return NO;
	}

	NSMutableSet<UIViewController *> *visited = [NSMutableSet set];
	for (UIViewController *current = viewController; current != nil && ![visited containsObject:current]; current = current.parentViewController) {
		if (current == ancestor) {
			return YES;
		}
		[visited addObject:current];
	}

	return NO;
}

static HBDDispatchCompletion HBDOnceDispatchResolve(RCTPromiseResolveBlock resolve) {
	__block BOOL settled = NO;
	return ^(NSDictionary *result) {
		if (settled) {
			return;
		}
		settled = YES;
		resolve(result ?: HBDDispatchResultFail(HBDDispatchCodeInvalidAction, nil));
	};
}

- (void)dispatch:(nonnull NSString *)sceneId action:(nonnull NSString *)action params:(nonnull NSDictionary *)params resolve:(nonnull RCTPromiseResolveBlock)resolve reject:(nonnull RCTPromiseRejectBlock)reject {
	[self.bridgeManager enqueueNavigationWithSceneId:sceneId action:action extras:params completion:HBDOnceDispatchResolve(resolve)];
}

- (void)planRemoval:(nonnull NSString *)sceneId action:(nonnull NSString *)action params:(nonnull NSDictionary *)params resolve:(nonnull RCTPromiseResolveBlock)resolve reject:(nonnull RCTPromiseRejectBlock)reject {
	[self.bridgeManager runWhenViewHierarchyReady:^{
		resolve([self.bridgeManager removalPlanWithSceneId:sceneId action:action extras:params ?: @{}]);
	} onCancelled:^{
		resolve(HBDRemovalPlan(@"noop", @[], nil, nil));
	}];
}

- (void)setRoot:(nonnull NSDictionary *)layout sticky:(BOOL)sticky resolve:(nonnull RCTPromiseResolveBlock)resolve reject:(nonnull RCTPromiseRejectBlock)reject {
	[self.bridgeManager enqueueSetRootWithLayout:layout completion:HBDOnceDispatchResolve(resolve)];
}

- (void)setResult:(nonnull NSString *)sceneId resultCode:(double)resultCode data:(NSDictionary * _Nullable)data {
	UIViewController *vc = [self.bridgeManager viewControllerBySceneId:sceneId];
	[vc hbd_setResultCode:resultCode resultData:data];
}

- (void)setDefaultOptions:(nonnull NSDictionary *)options {
	[HBDGlobalStyle createWithOptions:options];
}

- (void)updateOptions:(nonnull NSString *)sceneId options:(nonnull NSDictionary *)options {
	RCTLogInfo(@"[Navigation] updateOptions: %@", options);
	UIViewController *vc = [self.bridgeManager viewControllerBySceneId:sceneId];
	if ([vc isKindOfClass:[HBDViewController class]]) {
		[(HBDViewController *)vc updateOptions:options];
	}
}

- (void)setBeforeRemovePolicy:(nonnull NSString *)sceneId interceptPop:(BOOL)interceptPop interceptDismiss:(BOOL)interceptDismiss {
	UIViewController *vc = [self.bridgeManager viewControllerBySceneId:sceneId];
	if (vc) {
		vc.hbd_interceptBackPop = interceptPop;
	}
}

- (void)updateTabBar:(nonnull NSString *)sceneId item:(nonnull NSDictionary *)item {
	RCTLogInfo(@"[Navigation] updateTabBar: %@", item);
	UIViewController *vc = [self.bridgeManager viewControllerBySceneId:sceneId];
	UITabBarController *tabBarVC = [self tabBarControllerWithViewController:vc];
	if ([tabBarVC isKindOfClass:[HBDTabBarController class]]) {
		[(HBDTabBarController *)tabBarVC updateTabBar:item];
	}
}

- (void)setTabItem:(nonnull NSString *)sceneId items:(nonnull NSArray *)items {
	RCTLogInfo(@"[Navigation] setTabItem: %@", items);
	UIViewController *vc = [self.bridgeManager viewControllerBySceneId:sceneId];
	UITabBarController *tabBarVC = [self tabBarControllerWithViewController:vc];
	if ([tabBarVC isKindOfClass:[HBDTabBarController class]]) {
		[(HBDTabBarController *)tabBarVC setTabItem:items];
	}
}

- (UITabBarController *)tabBarControllerWithViewController:(UIViewController *)vc {
	if ([vc isKindOfClass:[UITabBarController class]]) {
		return (UITabBarController *)vc;
	}
	return vc.tabBarController;
}

@end
