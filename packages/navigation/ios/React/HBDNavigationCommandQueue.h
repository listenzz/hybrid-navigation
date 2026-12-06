#import "HBDNavigator.h"

NS_ASSUME_NONNULL_BEGIN

@class HBDNavigationCommandQueue;

@protocol HBDNavigationCommandQueueDelegate <NSObject>

- (BOOL)commandQueueIsReactModuleRegisterCompleted:(HBDNavigationCommandQueue *)queue;
- (BOOL)commandQueueCanInstallRoot:(HBDNavigationCommandQueue *)queue;
- (BOOL)commandQueueHasRootLayout:(HBDNavigationCommandQueue *)queue;
- (BOOL)commandQueueHasInstalledRoot:(HBDNavigationCommandQueue *)queue;
- (BOOL)commandQueueHasInteractiveTransition:(HBDNavigationCommandQueue *)queue;
- (void)commandQueue:(HBDNavigationCommandQueue *)queue
    executeSetRootWithLayout:(NSDictionary *)layout
                  completion:(HBDDispatchCompletion)completion;
- (void)commandQueue:(HBDNavigationCommandQueue *)queue
    executeDispatchWithSceneId:(NSString *)sceneId
                        action:(NSString *)action
                        extras:(NSDictionary *)extras
                    completion:(HBDDispatchCompletion)completion;

@end

@interface HBDNavigationCommandQueue : NSObject

@property(nonatomic, weak, nullable) id<HBDNavigationCommandQueueDelegate> delegate;
@property(nonatomic, assign, getter=isViewHierarchyReady) BOOL viewHierarchyReady;
@property(nonatomic, assign, readonly) NSUInteger activeCommandId;
@property(nonatomic, assign, readonly) NSUInteger commandQueueGeneration;
@property(nonatomic, assign, readonly) NSUInteger rootGeneration;
@property(nonatomic, assign, readonly) BOOL hasQueuedSetRoot;

- (NSUInteger)nextRootGeneration;

- (void)enqueueNavigationWithSceneId:(NSString *)sceneId
                              action:(NSString *)action
                              extras:(NSDictionary *)extras
                          completion:(nullable HBDDispatchCompletion)completion;

- (void)enqueueSetRootWithLayout:(NSDictionary *)layout
                      completion:(nullable HBDDispatchCompletion)completion;

- (void)drain;

- (void)runWhenViewHierarchyReady:(dispatch_block_t)task
                      onCancelled:(nullable dispatch_block_t)onCancelled;

- (void)supersedeAllCommandsWithReason:(NSString *)reason;

- (void)invalidateWithReason:(NSString *)reason;

@end

NS_ASSUME_NONNULL_END
