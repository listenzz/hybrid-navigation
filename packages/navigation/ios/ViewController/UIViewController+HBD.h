#import "HBDDrawerController.h"

#import <UIKit/UIKit.h>

NS_ASSUME_NONNULL_BEGIN

@class HBDGlobalStyle;

@interface UIViewController (HBD)

@property(nonatomic, assign) UIBarStyle hbd_barStyle;
@property(nonatomic, assign) BOOL hbd_backInteractive;
@property(nonatomic, assign) BOOL hbd_interceptBackPop;
@property(nonatomic, assign) BOOL hbd_statusBarHidden;

@property(nonatomic, copy, readonly) NSString *hbd_sceneId;
@property(nonatomic, copy, readonly, nullable) NSString *hbd_existingSceneId;
@property(nonatomic, copy, nullable) NSString *hbd_layout;
@property(nonatomic, copy, nullable) NSString *hbd_presentingSceneId;
@property(nonatomic, copy, nullable) NSString *hbd_pushCallerSceneId;
@property(nonatomic, assign) NSInteger hbd_resultCode;
@property(nonatomic, assign) NSInteger hbd_requestCode;
@property(nonatomic, copy, nullable) NSDictionary *hbd_resultData;
@property(nonatomic, assign, readonly) BOOL hbd_hasLocalResult;

- (BOOL)hbd_canPresentViewController;

- (BOOL)hbd_isBlockedFromVisibility;

- (void)hbd_syncVisibilityRecursively;

- (UIViewController *)hbd_modalHostViewController;

- (BOOL)hbd_isCoveredByPresentation;

- (BOOL)hbd_isCoveredInContainers;

- (NSArray<NSString *> *)hbd_collectLeafSceneIds;

+ (UIViewController *)hbd_resolveResultCarrier:(UIViewController *)carrier;

- (void)hbd_setLocalResultCode:(NSInteger)resultCode resultData:(nullable NSDictionary *)data;

- (void)hbd_restoreLocalResult:(BOOL)hasLocalResult resultCode:(NSInteger)resultCode resultData:(nullable NSDictionary *)data;

- (void)hbd_setResultCode:(NSInteger)resultCode resultData:(nullable NSDictionary *)data;

- (void)hbd_dismissForRootResetAnimated:(BOOL)animated completion:(nullable void (^)(void))completion;

- (void)hbd_markDestroyedRecursively;

- (void)hbd_didReceiveResultCode:(NSInteger)resultCode resultData:(nullable NSDictionary *)data requestCode:(NSInteger)requestCode;

- (nullable HBDDrawerController *)hbd_drawerController;

- (NSString *)hbd_mode;

- (HBDGlobalStyle *)hbd_globalStyle;

@end

NS_ASSUME_NONNULL_END
