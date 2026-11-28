#import "SceneDelegate.h"

#import <React/RCTLinkingManager.h>

@implementation SceneDelegate

- (void)scene:(UIScene *)scene willConnectToSession:(UISceneSession *)session options:(UISceneConnectionOptions *)connectionOptions {
    if (![scene isKindOfClass:[UIWindowScene class]]) {
        return;
    }

    UIWindowScene *windowScene = (UIWindowScene *)scene;
    UIWindow *window = [[UIWindow alloc] initWithWindowScene:windowScene];
    UIStoryboard *storyboard = [UIStoryboard storyboardWithName:@"LaunchScreen" bundle:nil];
    UIViewController *rootViewController = [storyboard instantiateInitialViewController];
    window.windowLevel = UIWindowLevelStatusBar + 1;
    window.rootViewController = rootViewController;
    self.window = window;
    [window makeKeyAndVisible];

    for (UIOpenURLContext *urlContext in connectionOptions.URLContexts) {
        [RCTLinkingManager application:UIApplication.sharedApplication openURL:urlContext.URL options:@{}];
    }
}

- (void)scene:(UIScene *)scene openURLContexts:(NSSet<UIOpenURLContext *> *)URLContexts {
    for (UIOpenURLContext *urlContext in URLContexts) {
        [RCTLinkingManager application:UIApplication.sharedApplication openURL:urlContext.URL options:@{}];
    }
}

@end
