#import "HBDNavigator.h"
#import <ReactCommon/RCTHost.h>

NS_ASSUME_NONNULL_BEGIN

extern NSString *const HBDReactModuleRegistryDidCompletedNotification;
extern NSString *const HBDReactBridgeWillReloadNotification;
extern const NSInteger HBDResultOK;
extern const NSInteger HBDResultCancel;
extern const NSInteger HBDResultBlock;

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
@property(nonatomic, copy, nullable) HBDDispatchCompletion didSetRoot;
@property(nonatomic, assign, readonly) NSUInteger activeCommandId;
@property(nonatomic, assign, readonly) NSUInteger rootGeneration;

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

- (void)registerPrewarmingViewController:(UIViewController *)vc;

- (void)unregisterPrewarmingViewController:(UIViewController *)vc;

- (nullable UIWindow *)mainWindow;

- (void)setRootViewController:(UIViewController *)rootViewController;

- (NSArray *)routeGraph;

- (nullable NSDictionary *)routeGraphWithViewController:(UIViewController *)vc;

- (nullable HBDViewController *)primaryViewController;

- (nullable HBDViewController *)primaryViewControllerWithViewController:(nullable UIViewController *)vc;

- (nullable NSString *)findSceneIdByModuleName:(NSString *)moduleName;

- (void)handleNavigationWithViewController:(UIViewController *)vc action:(NSString *)action extras:(NSDictionary *)extras completion:(HBDDispatchCompletion)completion;

- (void)enqueueNavigationWithSceneId:(NSString *)sceneId action:(NSString *)action extras:(NSDictionary *)extras completion:(nullable HBDDispatchCompletion)completion;

- (void)enqueueSetRootWithLayout:(NSDictionary *)layout completion:(nullable HBDDispatchCompletion)completion;

- (void)runWhenViewHierarchyReady:(dispatch_block_t)task;

- (void)runWhenViewHierarchyReady:(dispatch_block_t)task onCancelled:(nullable dispatch_block_t)onCancelled;

- (void)registerNavigator:(id<HBDNavigator>)navigator;

- (void)invalidate;

@end

NS_ASSUME_NONNULL_END
