#import "UIViewController+HBD.h"
#import "HBDOrientationCoordinator.h"
#import "HBDSceneLifecycleStateMachine.h"

#import <UIKit/UIKit.h>

@interface HBDViewController : UIViewController

@property(nonatomic, copy, readonly) NSString *moduleName;
@property(nonatomic, copy, readonly) NSDictionary *props;
@property(nonatomic, copy, readonly) NSDictionary *options;
@property(nonatomic, assign, readonly) BOOL animatedTransition;
@property(nonatomic, assign, readonly) HBDScreenOrientation screenOrientation;
@property(nonatomic, strong, readonly) HBDSceneLifecycleStateMachine *lifecycleStateMachine;

- (instancetype)initWithModuleName:(NSString *)moduleName props:(NSDictionary *)props options:(NSDictionary *)options NS_DESIGNATED_INITIALIZER;

- (void)setAppProperties:(NSDictionary *)props;

- (BOOL)isNativeManagedLifecycle;

- (void)sceneLifecycleDidChangeFromState:(HBDSceneLifecycleState)prevState toState:(HBDSceneLifecycleState)newState;

- (void)syncPendingVisibleEmissionIfNeeded;

- (void)markSceneDestroyed;

- (void)updateOptions:(NSDictionary *)options;

- (void)syncModalStatusBarCapture;

- (void)applyTabBarOptions:(NSDictionary *)options;

- (void)updateTabBarItem:(NSDictionary *)options;

@end
