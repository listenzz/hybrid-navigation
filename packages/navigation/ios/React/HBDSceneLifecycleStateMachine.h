#import <Foundation/Foundation.h>

NS_ASSUME_NONNULL_BEGIN

typedef NS_ENUM(NSInteger, HBDSceneLifecycleState) {
    HBDSceneLifecycleStateCreated,
    HBDSceneLifecycleStateVisible,
    HBDSceneLifecycleStateInvisible,
    HBDSceneLifecycleStateDestroyed,
};

FOUNDATION_EXPORT NSString *HBDSceneLifecycleStateToString(HBDSceneLifecycleState state);

typedef void (^HBDSceneLifecycleStateChangeBlock)(HBDSceneLifecycleState prevState, HBDSceneLifecycleState newState);
typedef BOOL (^HBDSceneLifecycleReadyBlock)(BOOL flushLayout);

@interface HBDSceneLifecycleStateMachine : NSObject

@property(nonatomic, assign, readonly) HBDSceneLifecycleState state;
@property(nonatomic, assign, readonly, getter=isMounted) BOOL mounted;
@property(nonatomic, assign, readonly, getter=isFirstRendered) BOOL firstRendered;
@property(nonatomic, assign, readonly, getter=isVisible) BOOL visible;
@property(nonatomic, copy, nullable) HBDSceneLifecycleStateChangeBlock onStateChange;
@property(nonatomic, copy, nullable) HBDSceneLifecycleReadyBlock readyForVisibleCheck;

- (void)markMounted;
- (void)markFirstRenderComplete;
- (void)viewWillAppearWithInteractiveTransition:(BOOL)interactive;
- (void)viewDidAppear;
- (void)viewDidLayoutSubviews;
- (void)viewWillDisappearWithInteractiveTransition:(BOOL)interactive;
- (void)viewDidDisappear;
- (void)markCovered;
- (void)syncVisibility;
- (void)handleReload;
- (void)markDestroyed;

@end

NS_ASSUME_NONNULL_END
