#import <UIKit/UIKit.h>

NS_ASSUME_NONNULL_BEGIN

@interface HBDDrawerController : UIViewController

@property(nonatomic, strong, readonly) UIViewController *contentController;
@property(nonatomic, strong, readonly) UIViewController *menuController;
@property(nonatomic, assign) BOOL menuInteractive;
@property(nonatomic, assign) CGFloat minDrawerMargin;
@property(nonatomic, assign) CGFloat maxDrawerWidth;

- (instancetype)initWithContentViewController:(UIViewController *)content menuViewController:(UIViewController *)menu;

- (void)openMenu;

- (void)openMenuWithCompletion:(nullable dispatch_block_t)completion;

- (void)closeMenu;

- (void)closeMenuWithCompletion:(nullable dispatch_block_t)completion;

- (void)toggleMenu;

- (void)toggleMenuWithCompletion:(nullable dispatch_block_t)completion;

- (BOOL)isMenuOpened;

@end

NS_ASSUME_NONNULL_END
