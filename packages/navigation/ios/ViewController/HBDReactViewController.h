#import "HBDViewController.h"

NS_ASSUME_NONNULL_BEGIN

@interface HBDReactViewController : HBDViewController

- (void)signalFirstRenderComplete;

- (BOOL)shouldPrewarmPush;

- (BOOL)prepareForAnimatedPushInView:(UIView *)hostView timeout:(NSTimeInterval)timeout completion:(dispatch_block_t)completion;

@end

NS_ASSUME_NONNULL_END
