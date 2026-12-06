#import "HBDNavigator.h"
#import <ReactCommon/RCTHost.h>

NS_ASSUME_NONNULL_BEGIN

extern NSString *const HBDReactModuleRegistryDidCompletedNotification;
extern NSString *const HBDReactBridgeWillReloadNotification;
extern const NSInteger HBDResultOK;
extern const NSInteger HBDResultCancel;

@class HBDGlobalStyle;
@class HBDReactBridgeManager;
@class HBDViewController;

@protocol HBDReactBridgeManagerDelegate <NSObject>

- (void)reactModuleRegisterDidCompleted:(HBDReactBridgeManager *)manager;

@end

@interface HBDReactBridgeManager : NSObject

+ (instancetype)get;

@property(nonatomic, strong, readonly, nullable) RCTHost *rctHost;
@property(nonatomic, strong) HBDGlobalStyle *globalStyle;
@property(nonatomic, weak, nullable) id<HBDReactBridgeManagerDelegate> delegate;
@property(nonatomic, assign, readonly, getter=isReactModuleRegisterCompleted) BOOL reactModuleRegisterCompleted;
@property(nonatomic, assign, getter=isViewHierarchyReady) BOOL viewHierarchyReady;
@property(nonatomic, assign) BOOL hasRootLayout;
@property(nonatomic, assign, readonly) NSUInteger activeCommandId;
@property(nonatomic, assign, readonly) NSUInteger rootGeneration;

- (BOOL)hasRegisteredLayoutForViewController:(UIViewController *)vc;

- (void)markViewHierarchyReadyIfManagedNativeRootExists;

- (void)installWithReactHost:(RCTHost *)rctHost;

- (void)registerNativeModule:(NSString *)moduleName forViewController:(Class)clazz;

- (BOOL)hasNativeModule:(NSString *)moduleName;

- (nullable Class)nativeModuleClass:(NSString *)moduleName;

- (void)registerReactModule:(NSString *)moduleName options:(nullable NSDictionary *)options;

- (nullable NSDictionary *)reactModuleOptions:(NSString *)moduleName;

- (BOOL)hasReactModule:(NSString *)moduleName;

- (void)startRegisterReactModule;

- (void)endRegisterReactModule;

- (nullable HBDViewController *)viewControllerWithModuleName:(NSString *)moduleName props:(nullable NSDictionary *)props options:(nullable NSDictionary *)options;

- (nullable UIViewController *)viewControllerWithLayout:(NSDictionary *)layout;

- (nullable UIViewController *)viewControllerBySceneId:(NSString *)sceneId;

- (nullable UIWindow *)mainWindow;

- (void)setRootViewController:(UIViewController *)rootViewController;

- (NSArray *)routeGraph;

- (nullable NSDictionary *)routeGraphWithViewController:(UIViewController *)vc;

- (nullable HBDViewController *)primaryViewController;

- (nullable HBDViewController *)primaryViewControllerWithViewController:(nullable UIViewController *)vc;

- (nullable HBDViewController *)primaryViewControllerInHierarchy:(nullable UIViewController *)vc;

- (nullable NSString *)findSceneIdByModuleName:(NSString *)moduleName;

- (void)handleNavigationWithViewController:(UIViewController *)vc action:(NSString *)action extras:(NSDictionary *)extras completion:(HBDDispatchCompletion)completion;

- (NSDictionary *)removalPlanWithSceneId:(NSString *)sceneId action:(NSString *)action extras:(NSDictionary *)extras;

- (void)enqueueNavigationWithSceneId:(NSString *)sceneId action:(NSString *)action extras:(NSDictionary *)extras completion:(nullable HBDDispatchCompletion)completion;

- (void)enqueueSetRootWithLayout:(NSDictionary *)layout completion:(nullable HBDDispatchCompletion)completion;

- (void)runWhenViewHierarchyReady:(dispatch_block_t)task;

- (void)runWhenViewHierarchyReady:(dispatch_block_t)task onCancelled:(nullable dispatch_block_t)onCancelled;

- (void)waitForTransitionOnViewController:(nullable UIViewController *)transitioning
                                commandId:(NSUInteger)commandId
                               retryCount:(NSUInteger)retryCount
                                   action:(dispatch_block_t)action
                                onTimeout:(nullable dispatch_block_t)onTimeout;

- (void)registerNavigator:(id<HBDNavigator>)navigator;

- (void)bindNavigationModule:(id)module;

- (void)invalidateForModule:(id)module;

- (void)invalidate;

@end

NS_ASSUME_NONNULL_END
