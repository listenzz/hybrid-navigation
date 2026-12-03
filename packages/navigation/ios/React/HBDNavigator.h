#import "HBDViewController.h"

NS_ASSUME_NONNULL_BEGIN

typedef void (^HBDDispatchCompletion)(NSDictionary *result);

static NSString *const HBDDispatchCodeOk = @"ok";
static NSString *const HBDDispatchCodeIntercepted = @"intercepted";
static NSString *const HBDDispatchCodeSceneNotFound = @"scene_not_found";
static NSString *const HBDDispatchCodeAlreadyPresenting = @"already_presenting";
static NSString *const HBDDispatchCodeCovered = @"covered";
static NSString *const HBDDispatchCodeNotReady = @"not_ready";
static NSString *const HBDDispatchCodeSuperseded = @"superseded";
static NSString *const HBDDispatchCodeInvalidAction = @"invalid_action";
static NSString *const HBDDispatchCodeHostUnavailable = @"host_unavailable";

static inline NSDictionary *HBDDispatchResultOk(void) {
    return @{ @"ok": @YES, @"code": HBDDispatchCodeOk };
}

static inline NSDictionary *HBDDispatchResultOkWithSceneId(NSString * _Nullable sceneId) {
    if (sceneId.length > 0) {
        return @{ @"ok": @YES, @"code": HBDDispatchCodeOk, @"sceneId": sceneId };
    }
    return HBDDispatchResultOk();
}

static inline NSDictionary *HBDDispatchResultFail(NSString *code, NSString * _Nullable message) {
    if (message.length > 0) {
        return @{ @"ok": @NO, @"code": code ?: HBDDispatchCodeInvalidAction, @"message": message };
    }
    return @{ @"ok": @NO, @"code": code ?: HBDDispatchCodeInvalidAction };
}

@protocol HBDNavigator <NSObject>

@property(nonatomic, copy, readonly) NSString *name;
@property(nonatomic, copy, readonly) NSArray<NSString *> *supportActions;

- (nullable UIViewController *)viewControllerWithLayout:(NSDictionary *)layout;

- (nullable NSDictionary *)routeGraphWithViewController:(UIViewController *)vc;

- (nullable HBDViewController *)primaryViewControllerWithViewController:(UIViewController *)vc;

- (void)handleNavigationWithViewController:(UIViewController *)vc action:(NSString *)action extras:(NSDictionary *)extras completion:(HBDDispatchCompletion)completion;

- (void)invalidate;

@end

NS_ASSUME_NONNULL_END
