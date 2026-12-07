#import <UIKit/UIKit.h>

@interface HBDNavigationController : UINavigationController

@property(nonatomic, assign, readonly, getter=isAwaitingPopResult) BOOL awaitingPopResult;

@end
