#import "HBDDrawerController.h"

#import <UIKit/UIKit.h>

NS_ASSUME_NONNULL_BEGIN

@class HBDGlobalStyle;

@interface UIViewController (HBD)

@property(nonatomic, assign) UIBarStyle hbd_barStyle;
@property(nonatomic, assign) BOOL hbd_backInteractive;
@property(nonatomic, assign) BOOL hbd_beforeRemoveEnabled;
@property(nonatomic, assign) BOOL hbd_statusBarHidden;

@property(nonatomic, copy, readonly) NSString *hbd_sceneId;
@property(nonatomic, copy, nullable) NSString *hbd_presentingSceneId;
@property(nonatomic, assign) NSInteger hbd_resultCode;
@property(nonatomic, assign) NSInteger hbd_requestCode;
@property(nonatomic, copy, nullable) NSDictionary *hbd_resultData;

- (BOOL)hbd_canPresentViewController;

- (void)hbd_setLocalResultCode:(NSInteger)resultCode resultData:(nullable NSDictionary *)data;

- (void)hbd_setResultCode:(NSInteger)resultCode resultData:(nullable NSDictionary *)data;

- (void)hbd_didReceiveResultCode:(NSInteger)resultCode resultData:(nullable NSDictionary *)data requestCode:(NSInteger)requestCode;

- (nullable HBDDrawerController *)hbd_drawerController;

- (NSString *)hbd_mode;

- (HBDGlobalStyle *)hbd_globalStyle;

@end

NS_ASSUME_NONNULL_END
