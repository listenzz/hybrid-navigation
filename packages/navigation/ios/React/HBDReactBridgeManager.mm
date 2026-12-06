#import "HBDReactBridgeManager.h"

#import "HBDGlobalStyle.h"
#import "HBDNativeEvent.h"
#import "HBDNavigationCommandQueue.h"
#import "HBDNavigatorRegistry.h"
#import "HBDReactViewController.h"
#import "HBDTabBarController.h"
#import "HBDUtils.h"
#import "UIViewController+HBD.h"

#import <React/RCTLog.h>
#import <React/RCTUtils.h>

NSString *const HBDReactModuleRegistryDidCompletedNotification = @"HBDReactModuleRegistryDidCompletedNotification";
NSString *const HBDReactBridgeWillReloadNotification = @"HBDReactBridgeWillReloadNotification";
const NSInteger HBDResultOK = -1;
const NSInteger HBDResultCancel = 0;

@interface HBDReactBridgeManager () <HBDNavigationCommandQueueDelegate>

@property(nonatomic, strong) NSMutableDictionary *nativeModules;
@property(nonatomic, strong) NSMutableDictionary *reactModules;
@property(nonatomic, assign, readwrite, getter=isReactModuleRegisterCompleted) BOOL reactModuleRegisterCompleted;
@property(nonatomic, strong) HBDNavigatorRegistry *navigatorRegistry;
@property(nonatomic, strong) HBDNavigationCommandQueue *commandQueue;

@property(nonatomic, weak, nullable) UIWindow *window;
@property(nonatomic, strong, nullable) UIWindow *ownedFallbackWindow;
@property(nonatomic, weak, nullable) id activeNavigationModule;

@end

@implementation HBDReactBridgeManager

+ (instancetype)get {
    static dispatch_once_t onceToken;
    static HBDReactBridgeManager *manager;
    dispatch_once(&onceToken, ^{
        manager = [[self alloc] init];
    });
    return manager;
}

- (instancetype)init {
    if (self = [super init]) {
        _nativeModules = [[NSMutableDictionary alloc] init];
        _reactModules = [[NSMutableDictionary alloc] init];
        _reactModuleRegisterCompleted = NO;
        _navigatorRegistry = [[HBDNavigatorRegistry alloc] init];
        _globalStyle = [[HBDGlobalStyle alloc] initWithOptions:@{}];
        _commandQueue = [[HBDNavigationCommandQueue alloc] init];
        _commandQueue.delegate = self;
        NSNotificationCenter *center = [NSNotificationCenter defaultCenter];
        [center addObserver:self selector:@selector(handleHostWindowAvailabilityDidChange:) name:UISceneWillConnectNotification object:nil];
        [center addObserver:self selector:@selector(handleHostWindowAvailabilityDidChange:) name:UISceneDidActivateNotification object:nil];
        [center addObserver:self selector:@selector(handleHostWindowAvailabilityDidChange:) name:UIWindowDidBecomeKeyNotification object:nil];
    }
    return self;
}

- (void)dealloc {
    [[NSNotificationCenter defaultCenter] removeObserver:self];
}

- (void)handleHostWindowAvailabilityDidChange:(NSNotification *)notification {
    dispatch_async(dispatch_get_main_queue(), ^{
        if ([self mainWindow] != nil) {
            [self.commandQueue drain];
            [self markViewHierarchyReadyIfManagedNativeRootExists];
        }
    });
}

- (void)setGlobalStyle:(HBDGlobalStyle *)globalStyle {
    _globalStyle = globalStyle ?: [[HBDGlobalStyle alloc] initWithOptions:@{}];
    [self applyGlobalStyleToHierarchy];
}

#pragma mark - Command Queue Forwarding

- (BOOL)isViewHierarchyReady {
    return self.commandQueue.isViewHierarchyReady;
}

- (void)setViewHierarchyReady:(BOOL)viewHierarchyReady {
    self.commandQueue.viewHierarchyReady = viewHierarchyReady;
}

- (NSUInteger)activeCommandId {
    return self.commandQueue.activeCommandId;
}

- (NSUInteger)rootGeneration {
    return self.commandQueue.rootGeneration;
}

- (void)runWhenViewHierarchyReady:(dispatch_block_t)task {
    [self runWhenViewHierarchyReady:task onCancelled:nil];
}

- (void)runWhenViewHierarchyReady:(dispatch_block_t)task onCancelled:(nullable dispatch_block_t)onCancelled {
    [self.commandQueue runWhenViewHierarchyReady:task onCancelled:onCancelled];
}

- (void)enqueueNavigationWithSceneId:(NSString *)sceneId
                              action:(NSString *)action
                              extras:(NSDictionary *)extras
                          completion:(nullable HBDDispatchCompletion)completion {
    [self.commandQueue enqueueNavigationWithSceneId:sceneId action:action extras:extras completion:completion];
}

- (void)enqueueSetRootWithLayout:(NSDictionary *)layout completion:(nullable HBDDispatchCompletion)completion {
    [self.commandQueue enqueueSetRootWithLayout:layout completion:completion];
}

#pragma mark - HBDNavigationCommandQueueDelegate

- (BOOL)commandQueueIsReactModuleRegisterCompleted:(HBDNavigationCommandQueue *)queue {
    return self.isReactModuleRegisterCompleted;
}

- (BOOL)commandQueueCanInstallRoot:(HBDNavigationCommandQueue *)queue {
    return [self mainWindow] != nil;
}

- (BOOL)commandQueueHasRootLayout:(HBDNavigationCommandQueue *)queue {
    return self.hasRootLayout;
}

- (BOOL)commandQueueHasInstalledRoot:(HBDNavigationCommandQueue *)queue {
    UIViewController *root = [self mainWindow].rootViewController;
    if (!root) {
        return NO;
    }
    return [self hasRegisteredLayoutForViewController:root] || [self primaryViewControllerWithViewController:root] != nil;
}

- (BOOL)commandQueueHasInteractiveTransition:(HBDNavigationCommandQueue *)queue {
    UIViewController *root = [self mainWindow].rootViewController;
    if (!root) {
        return NO;
    }
    NSArray<UIViewController *> *layers = [self presentationLayersFromRoot:root];
    for (UIViewController *layer in layers) {
        if ([self hasInteractiveTransitionInHierarchy:layer visited:[NSMutableSet set]]) {
            return YES;
        }
    }
    return NO;
}

- (BOOL)hasInteractiveTransitionInHierarchy:(nullable UIViewController *)vc visited:(NSMutableSet<UIViewController *> *)visited {
    if (!vc || [visited containsObject:vc]) {
        return NO;
    }
    [visited addObject:vc];
    if (vc.transitionCoordinator.isInteractive) {
        return YES;
    }
    for (UIViewController *child in vc.childViewControllers) {
        if ([self hasInteractiveTransitionInHierarchy:child visited:visited]) {
            return YES;
        }
    }
    if ([vc isKindOfClass:[HBDDrawerController class]]) {
        HBDDrawerController *drawer = (HBDDrawerController *)vc;
        if ([self hasInteractiveTransitionInHierarchy:drawer.contentController visited:visited] ||
            [self hasInteractiveTransitionInHierarchy:drawer.menuController visited:visited]) {
            return YES;
        }
    }
    return NO;
}

- (void)waitForTransitionOnViewController:(nullable UIViewController *)transitioning
                                commandId:(NSUInteger)commandId
                               retryCount:(NSUInteger)retryCount
                                   action:(dispatch_block_t)action
                                onTimeout:(nullable dispatch_block_t)onTimeout {
    if (!transitioning) {
        if (action) {
            action();
        }
        return;
    }
    __weak HBDReactBridgeManager *weakSelf = self;
    dispatch_block_t runIfActive = ^{
        HBDReactBridgeManager *strongSelf = weakSelf;
        if (!strongSelf) {
            return;
        }
        if (commandId != 0 && strongSelf.activeCommandId != commandId) {
            return;
        }
        if (action) {
            action();
        }
    };
    id<UIViewControllerTransitionCoordinator> coordinator = transitioning.transitionCoordinator;
    if (coordinator) {
        [coordinator animateAlongsideTransition:nil completion:^(id<UIViewControllerTransitionCoordinatorContext> context) {
            dispatch_async(dispatch_get_main_queue(), runIfActive);
        }];
        return;
    }
    if (retryCount < 3) {
        dispatch_async(dispatch_get_main_queue(), runIfActive);
        return;
    }
    if (onTimeout) {
        onTimeout();
    }
}

- (void)markViewHierarchyReadyIfManagedNativeRootExists {
    if (!self.isReactModuleRegisterCompleted || self.hasRootLayout || self.isViewHierarchyReady || self.commandQueue.hasQueuedSetRoot) {
        return;
    }
    UIViewController *root = [self mainWindow].rootViewController;
    if (!root) {
        return;
    }
    HBDViewController *primary = [self primaryViewControllerWithViewController:root];
    if (primary && primary.lifecycleStateMachine.isFirstRendered) {
        self.viewHierarchyReady = YES;
    }
}

- (void)commandQueue:(HBDNavigationCommandQueue *)queue
    executeSetRootWithLayout:(NSDictionary *)layout
                  completion:(HBDDispatchCompletion)completion {
    UIViewController *vc = [self viewControllerWithLayout:layout];
    if (!vc) {
        RCTLogError(@"[Navigation] 无法创建 ViewController for layout: %@", layout);
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Unable to create ViewController for layout."));
        return;
    }
    if (![self mainWindow]) {
        completion(HBDDispatchResultFail(HBDDispatchCodeHostUnavailable, @"Navigation host window is unavailable."));
        return;
    }
    self.hasRootLayout = YES;
    [self installRootViewController:vc completion:completion];
}

- (void)commandQueue:(HBDNavigationCommandQueue *)queue
    executeDispatchWithSceneId:(NSString *)sceneId
                        action:(NSString *)action
                        extras:(NSDictionary *)extras
                    completion:(HBDDispatchCompletion)completion {
    UIViewController *vc = [self viewControllerBySceneId:sceneId];
    if (!vc) {
        RCTLogInfo(@"[Navigation] Can't find target scene for action: %@", action);
        completion(HBDDispatchResultFail(HBDDispatchCodeSceneNotFound, [NSString stringWithFormat:@"Can't find target scene for action: %@", action]));
        return;
    }

    [self handleNavigationWithViewController:vc action:action extras:extras completion:completion];
}

#pragma mark - Window Resolution

- (nullable UIWindow *)mainWindow {
    UIWindow *cached = self.window;
    if (cached) {
        UIWindowScene *scene = cached.windowScene;
        if (!scene || scene.activationState != UISceneActivationStateUnattached) {
            return cached;
        }
    }
    UIWindow *resolved = [self discoverDefaultWindow];
    self.window = resolved;
    return resolved;
}

- (nullable UIWindowScene *)activeWindowScene {
    NSSet<UIScene *> *connectedScenes = RCTSharedApplication().connectedScenes;
    UIWindowScene *fallbackScene = nil;
    for (UIScene *scene in connectedScenes) {
        if (![scene isKindOfClass:[UIWindowScene class]]) {
            continue;
        }
        UIWindowScene *windowScene = (UIWindowScene *)scene;
        if (windowScene.activationState == UISceneActivationStateForegroundActive) {
            return windowScene;
        }
        if (!fallbackScene || windowScene.activationState == UISceneActivationStateForegroundInactive) {
            fallbackScene = windowScene;
        }
    }
    return fallbackScene;
}

- (nullable UIWindow *)discoverDefaultWindow {
    UIWindowScene *windowScene = [self activeWindowScene];
    if (windowScene) {
        id<UISceneDelegate> sceneDelegate = windowScene.delegate;
        if ([sceneDelegate respondsToSelector:@selector(window)]) {
            UIWindow *delegateWindow = [(id<UIWindowSceneDelegate>)sceneDelegate window];
            if (delegateWindow) {
                self.ownedFallbackWindow = nil;
                return delegateWindow;
            }
        }
        if (@available(iOS 15.0, *)) {
            if (windowScene.keyWindow) {
                self.ownedFallbackWindow = nil;
                return windowScene.keyWindow;
            }
        }
        for (UIWindow *window in windowScene.windows) {
            if (window.isKeyWindow) {
                self.ownedFallbackWindow = nil;
                return window;
            }
        }
        if (windowScene.windows.firstObject) {
            self.ownedFallbackWindow = nil;
            return windowScene.windows.firstObject;
        }
        UIWindow *newWindow = [[UIWindow alloc] initWithWindowScene:windowScene];
        newWindow.backgroundColor = UIColor.whiteColor;
        if ([sceneDelegate respondsToSelector:@selector(setWindow:)]) {
            [(id<UIWindowSceneDelegate>)sceneDelegate setWindow:newWindow];
            self.ownedFallbackWindow = nil;
        } else {
            self.ownedFallbackWindow = newWindow;
        }
        return newWindow;
    }

    if (NSBundle.mainBundle.infoDictionary[@"UIApplicationSceneManifest"] != nil) {
        return nil;
    }

    id<UIApplicationDelegate> appDelegate = RCTSharedApplication().delegate;
    UIWindow *appWindow = [appDelegate respondsToSelector:@selector(window)] ? appDelegate.window : nil;
    if (!appWindow) {
        appWindow = [[UIWindow alloc] initWithFrame:[UIScreen mainScreen].bounds];
        appWindow.backgroundColor = UIColor.whiteColor;
        if ([appDelegate respondsToSelector:@selector(setWindow:)]) {
            appDelegate.window = appWindow;
            self.ownedFallbackWindow = nil;
        } else {
            self.ownedFallbackWindow = appWindow;
        }
    } else {
        self.ownedFallbackWindow = nil;
    }
    return appWindow;
}

#pragma mark - Root Presentation & Invalidation

- (void)setRootViewController:(UIViewController *)rootViewController {
    self.hasRootLayout = NO;
    [self.commandQueue supersedeAllCommandsWithReason:@"Navigation command was superseded by a native setRootViewController call."];
    [self installRootViewController:rootViewController completion:nil];
}

- (void)installRootViewController:(UIViewController *)rootViewController
                       completion:(nullable HBDDispatchCompletion)completion {
    NSUInteger generation = self.commandQueue.commandQueueGeneration;
    UIWindow *targetWindow = [self mainWindow];
    if (!targetWindow) {
        if (completion) {
            completion(HBDDispatchResultFail(HBDDispatchCodeHostUnavailable, @"Navigation host window is unavailable."));
        }
        return;
    }
    NSUInteger rootGen = [self.commandQueue nextRootGeneration];

    [self continueSetRootViewController:rootViewController
                               onWindow:targetWindow
                             generation:generation
                         rootGeneration:rootGen
                             retryCount:0
                             completion:completion];
}

- (void)continueSetRootViewController:(UIViewController *)rootViewController
                             onWindow:(UIWindow *)targetWindow
                           generation:(NSUInteger)generation
                       rootGeneration:(NSUInteger)rootGen
                           retryCount:(NSUInteger)retryCount
                           completion:(nullable HBDDispatchCompletion)completion {
    if (generation != self.commandQueue.commandQueueGeneration || rootGen != self.rootGeneration) {
        return;
    }

    UIViewController *currentRoot = targetWindow.rootViewController;
    UIViewController *transitioning = nil;
    NSMutableSet<UIViewController *> *visited = [NSMutableSet set];
    UIViewController *cursor = currentRoot;
    while (cursor != nil && ![visited containsObject:cursor]) {
        [visited addObject:cursor];
        if (cursor.transitionCoordinator != nil || cursor.isBeingDismissed || cursor.isBeingPresented) {
            transitioning = cursor;
            break;
        }
        cursor = cursor.presentedViewController;
    }

    if (transitioning && (transitioning.transitionCoordinator != nil || retryCount < 3)) {
        __weak HBDReactBridgeManager *weakSelf = self;
        [self waitForTransitionOnViewController:transitioning
                                      commandId:self.activeCommandId
                                     retryCount:retryCount
                                         action:^{
            [weakSelf continueSetRootViewController:rootViewController
                                           onWindow:targetWindow
                                         generation:generation
                                     rootGeneration:rootGen
                                         retryCount:retryCount + 1
                                         completion:completion];
        } onTimeout:nil];
        return;
    }

    self.viewHierarchyReady = NO;
    [[HBDNativeEvent getInstance] emitWillSetRoot];

    UIViewController *presentedViewController = currentRoot.presentedViewController;
    if (presentedViewController && !presentedViewController.isBeingDismissed) {
        if (currentRoot != rootViewController) {
            [currentRoot hbd_markDestroyedRecursively];
        }
        [currentRoot hbd_dismissForRootResetAnimated:NO completion:^{
            if (generation != self.commandQueue.commandQueueGeneration || rootGen != self.rootGeneration) {
                return;
            }
            [self performSetRootViewController:rootViewController
                                      onWindow:targetWindow
                                      animated:NO
                                    generation:generation
                                rootGeneration:rootGen
                                    completion:completion];
        }];
    } else {
        [self performSetRootViewController:rootViewController
                                  onWindow:targetWindow
                                  animated:YES
                                generation:generation
                            rootGeneration:rootGen
                                completion:completion];
    }
}

- (void)performSetRootViewController:(UIViewController *)rootViewController
                            onWindow:(UIWindow *)targetWindow
                            animated:(BOOL)animated
                          generation:(NSUInteger)generation
                      rootGeneration:(NSUInteger)rootGen
                          completion:(nullable HBDDispatchCompletion)completion {
    void (^applyRoot)(void) = ^{
        UIViewController *oldRoot = targetWindow.rootViewController;
        targetWindow.rootViewController = rootViewController;
        targetWindow.windowLevel = UIWindowLevelNormal;
        if (!targetWindow.isKeyWindow) {
            [targetWindow makeKeyAndVisible];
        }
        if (oldRoot && oldRoot != rootViewController) {
            [oldRoot hbd_markDestroyedRecursively];
        }
    };
    void (^completeRoot)(void) = ^{
        if (generation != self.commandQueue.commandQueueGeneration || rootGen != self.rootGeneration) {
            return;
        }
        self.viewHierarchyReady = YES;
        if (completion) {
            completion(HBDDispatchResultOk());
        }
        [[HBDNativeEvent getInstance] emitDidSetRoot];
    };
    if (animated) {
        [UIView transitionWithView:targetWindow duration:0.15f options:UIViewAnimationOptionTransitionCrossDissolve animations:^{
            BOOL oldState = [UIView areAnimationsEnabled];
            [UIView setAnimationsEnabled:NO];
            applyRoot();
            [UIView setAnimationsEnabled:oldState];
        } completion:^(BOOL finished) {
            completeRoot();
        }];
    } else {
        applyRoot();
        completeRoot();
    }
}

- (void)bindNavigationModule:(id)module {
    if (!module) {
        return;
    }
    dispatch_block_t bindBlock = ^{
        id previous = self.activeNavigationModule;
        if (previous && previous != module) {
            [self invalidate];
        }
        self.activeNavigationModule = module;
    };
    if ([NSThread isMainThread]) {
        bindBlock();
    } else {
        dispatch_async(dispatch_get_main_queue(), bindBlock);
    }
}

- (void)invalidateForModule:(id)module {
    if (!module || self.activeNavigationModule != module) {
        return;
    }
    self.activeNavigationModule = nil;
    [self invalidate];
}

- (void)invalidate {
    RCTLogInfo(@"[Navigation] HBDReactBridgeManager#invalidate");
    [NSObject cancelPreviousPerformRequestsWithTarget:self];

    [[NSNotificationCenter defaultCenter] postNotificationName:HBDReactBridgeWillReloadNotification object:self];

    self.window = nil;
    self.ownedFallbackWindow = nil;
    [self.commandQueue invalidateWithReason:@"Navigation host was invalidated."];

    NSArray<id<HBDNavigator>> *navigators = [self.navigatorRegistry allNavigators];
    for (id<HBDNavigator> navigator in navigators) {
        [navigator invalidate];
    }

    self.reactModuleRegisterCompleted = NO;
}

#pragma mark - Global Style & Registry

- (NSArray<UIViewController *> *)presentationLayersFromRoot:(nullable UIViewController *)root {
    if (!root) {
        return @[];
    }
    NSMutableArray<UIViewController *> *layers = [NSMutableArray array];
    UIViewController *current = root;
    while (current != nil && ![layers containsObject:current]) {
        [layers addObject:current];
        UIViewController *presented = current.presentedViewController;
        if (presented && !presented.isBeingDismissed) {
            current = presented;
        } else {
            break;
        }
    }
    return layers;
}

- (void)applyGlobalStyleToHierarchy {
    UIWindow *targetWindow = [self mainWindow];
    if (!targetWindow.rootViewController) {
        return;
    }
    HBDGlobalStyle *style = self.globalStyle ?: [HBDGlobalStyle globalStyle];
    NSArray<UIViewController *> *layers = [self presentationLayersFromRoot:targetWindow.rootViewController];
    NSMutableSet<UIViewController *> *visited = [NSMutableSet set];
    for (UIViewController *layer in layers) {
        [self applyGlobalStyle:style toViewController:layer visited:visited];
    }
}

- (void)applyGlobalStyle:(HBDGlobalStyle *)style
        toViewController:(UIViewController *)vc
                 visited:(NSMutableSet<UIViewController *> *)visited {
    if (!vc || [visited containsObject:vc]) {
        return;
    }
    [visited addObject:vc];
    if ([vc isKindOfClass:[HBDTabBarController class]]) {
        [(HBDTabBarController *)vc applyGlobalStyle:style];
    }
    for (UIViewController *child in vc.childViewControllers) {
        [self applyGlobalStyle:style toViewController:child visited:visited];
    }
    if ([vc isKindOfClass:[HBDDrawerController class]]) {
        HBDDrawerController *drawer = (HBDDrawerController *)vc;
        [self applyGlobalStyle:style toViewController:drawer.contentController visited:visited];
        [self applyGlobalStyle:style toViewController:drawer.menuController visited:visited];
    }
}

- (void)installWithReactHost:(RCTHost *)rctHost {
    _rctHost = rctHost;
}

- (void)registerNativeModule:(NSString *)moduleName forViewController:(Class)clazz {
    [_nativeModules setObject:clazz forKey:moduleName];
}

- (BOOL)hasNativeModule:(NSString *)moduleName {
    return _nativeModules[moduleName] != nil;
}

- (Class)nativeModuleClass:(NSString *)moduleName {
    return _nativeModules[moduleName];
}

- (void)registerReactModule:(NSString *)moduleName options:(NSDictionary *)options {
    if (![moduleName isKindOfClass:[NSString class]] || moduleName.length == 0) {
        return;
    }
    _reactModules[moduleName] = [options isKindOfClass:[NSDictionary class]] ? options : @{};
}

- (NSDictionary *)reactModuleOptions:(NSString *)moduleName {
    return _reactModules[moduleName];
}

- (BOOL)hasReactModule:(NSString *)moduleName {
    return _reactModules[moduleName] != nil;
}

- (void)startRegisterReactModule {
    _reactModuleRegisterCompleted = NO;
    [_reactModules removeAllObjects];
}

- (void)endRegisterReactModule {
    _reactModuleRegisterCompleted = YES;
    [self.commandQueue drain];
    if (self.delegate != nil) {
        [self.delegate reactModuleRegisterDidCompleted:self];
    }
    [self markViewHierarchyReadyIfManagedNativeRootExists];
    [self syncPendingVisibleEmissions];
    [[NSNotificationCenter defaultCenter] postNotificationName:HBDReactModuleRegistryDidCompletedNotification object:nil];
}

- (void)syncPendingVisibleEmissions {
    UIViewController *root = [self mainWindow].rootViewController;
    if (!root) {
        return;
    }
    NSArray<UIViewController *> *layers = [self presentationLayersFromRoot:root];
    NSMutableSet<UIViewController *> *visited = [NSMutableSet set];
    for (UIViewController *layer in layers) {
        [self syncPendingVisibleEmissionInHierarchy:layer visited:visited];
    }
}

- (void)syncPendingVisibleEmissionInHierarchy:(nullable UIViewController *)vc visited:(NSMutableSet<UIViewController *> *)visited {
    if (!vc || [visited containsObject:vc]) {
        return;
    }
    [visited addObject:vc];
    if ([vc isKindOfClass:[HBDViewController class]]) {
        [(HBDViewController *)vc syncPendingVisibleEmissionIfNeeded];
    }
    for (UIViewController *child in vc.childViewControllers) {
        [self syncPendingVisibleEmissionInHierarchy:child visited:visited];
    }
    if ([vc isKindOfClass:[HBDDrawerController class]]) {
        HBDDrawerController *drawer = (HBDDrawerController *)vc;
        [self syncPendingVisibleEmissionInHierarchy:drawer.contentController visited:visited];
        [self syncPendingVisibleEmissionInHierarchy:drawer.menuController visited:visited];
    }
}

- (BOOL)hasRegisteredLayoutForViewController:(UIViewController *)vc {
    return [self.navigatorRegistry layoutForViewController:vc] != nil;
}

#pragma mark - ViewController Factory & Hierarchy Queries

- (UIViewController *)createViewControllerWithLayout:(NSDictionary *)layout {
    if (![layout isKindOfClass:[NSDictionary class]]) {
        return nil;
    }
    NSArray<NSString *> *layouts = [self.navigatorRegistry allLayouts];
    for (NSString *name in layouts) {
        if (![[layout allKeys] containsObject:name]) {
            continue;
        }

        id<HBDNavigator> navigator = [self.navigatorRegistry navigatorForLayout:name];
        UIViewController *vc = [navigator viewControllerWithLayout:layout];
        if (vc) {
            [self.navigatorRegistry setLayout:name forViewController:vc];
        }
        return vc;
    }

    return nil;
}

- (UIViewController *)viewControllerWithLayout:(NSDictionary *)layout {
    if (!self.isReactModuleRegisterCompleted) {
        return nil;
    }

    UIViewController *vc = [self createViewControllerWithLayout:layout];

    if (!vc) {
        RCTLogError(@"[Navigation] Can't find a navigator that can handle layout '%@'. Did you forget to register?", layout);
        return nil;
    }

    return vc;
}

- (nullable HBDViewController *)viewControllerWithModuleName:(NSString *)moduleName props:(NSDictionary *)props options:(NSDictionary *)options {
    if (!self.isReactModuleRegisterCompleted) {
        RCTLogError(@"[Navigation] React module registration hasn't completed yet; cannot create module '%@'.", moduleName);
        return nil;
    }

    if (![moduleName isKindOfClass:[NSString class]] || moduleName.length == 0) {
        RCTLogError(@"[Navigation] Module name is empty.");
        return nil;
    }

    if (![props isKindOfClass:[NSDictionary class]]) {
        props = @{};
    }

    if (![options isKindOfClass:[NSDictionary class]]) {
        options = @{};
    }

    if ([self hasReactModule:moduleName]) {
        NSDictionary *staticOptions = [self reactModuleOptions:moduleName];
        options = [HBDUtils mergeItem:options withTarget:staticOptions];
        return [[HBDReactViewController alloc] initWithModuleName:moduleName props:props options:options];
    } else {
        Class clazz = [self nativeModuleClass:moduleName];
        if (!clazz) {
            RCTLogError(@"[Navigation] Can't find module named '%@'. Did you forget to register it?", moduleName);
            return nil;
        }
        return [[clazz alloc] initWithModuleName:moduleName props:props options:options];
    }
}

- (nullable UIViewController *)viewControllerBySceneId:(NSString *)sceneId {
    if (sceneId.length == 0) {
        return nil;
    }
    UIWindow *targetWindow = [self mainWindow];
    NSArray<UIViewController *> *layers = [self presentationLayersFromRoot:targetWindow.rootViewController];
    NSMutableSet<UIViewController *> *visited = [NSMutableSet set];
    for (NSInteger i = (NSInteger)layers.count - 1; i >= 0; i--) {
        UIViewController *found = [self viewControllerWithSceneId:sceneId
                                                   viewController:layers[(NSUInteger)i]
                                                          visited:visited];
        if (found) {
            return found;
        }
    }
    return nil;
}

- (nullable UIViewController *)viewControllerWithSceneId:(NSString *)sceneId
                                          viewController:(nullable UIViewController *)vc
                                                 visited:(NSMutableSet<UIViewController *> *)visited {
    if (!vc || [visited containsObject:vc]) {
        return nil;
    }
    [visited addObject:vc];
    if ([vc.hbd_sceneId isEqualToString:sceneId]) {
        return vc;
    }

    NSArray<UIViewController *> *children = vc.childViewControllers;
    for (NSInteger i = (NSInteger)children.count - 1; i >= 0; i--) {
        UIViewController *target = [self viewControllerWithSceneId:sceneId
                                                    viewController:children[(NSUInteger)i]
                                                           visited:visited];
        if (target) {
            return target;
        }
    }
    if ([vc isKindOfClass:[HBDDrawerController class]]) {
        HBDDrawerController *drawer = (HBDDrawerController *)vc;
        UIViewController *target = [self viewControllerWithSceneId:sceneId viewController:drawer.menuController visited:visited];
        if (target) {
            return target;
        }
        target = [self viewControllerWithSceneId:sceneId viewController:drawer.contentController visited:visited];
        if (target) {
            return target;
        }
    }

    return nil;
}

- (nullable NSString *)findSceneIdByModuleName:(NSString *)moduleName {
    if (moduleName.length == 0) {
        return nil;
    }
    UIWindow *targetWindow = [self mainWindow];
    NSArray<UIViewController *> *layers = [self presentationLayersFromRoot:targetWindow.rootViewController];
    NSMutableSet<UIViewController *> *visited = [NSMutableSet set];
    for (NSInteger i = (NSInteger)layers.count - 1; i >= 0; i--) {
        NSString *sceneId = [self findSceneIdByModuleName:moduleName
                                       withViewController:layers[(NSUInteger)i]
                                                  visited:visited];
        if (sceneId) {
            return sceneId;
        }
    }
    return nil;
}

- (nullable NSString *)findSceneIdByModuleName:(NSString *)moduleName
                            withViewController:(nullable UIViewController *)vc
                                       visited:(NSMutableSet<UIViewController *> *)visited {
    if (!vc || [visited containsObject:vc]) {
        return nil;
    }
    [visited addObject:vc];
    if ([vc isKindOfClass:[HBDViewController class]]) {
        HBDViewController *hbd = (HBDViewController *)vc;
        if ([moduleName isEqualToString:hbd.moduleName]) {
            return hbd.hbd_sceneId;
        }
    }

    NSArray<UIViewController *> *children = vc.childViewControllers;
    for (NSInteger i = (NSInteger)children.count - 1; i >= 0; i--) {
        NSString *sceneId = [self findSceneIdByModuleName:moduleName
                                       withViewController:children[(NSUInteger)i]
                                                  visited:visited];
        if (sceneId) {
            return sceneId;
        }
    }
    if ([vc isKindOfClass:[HBDDrawerController class]]) {
        HBDDrawerController *drawer = (HBDDrawerController *)vc;
        NSString *sceneId = [self findSceneIdByModuleName:moduleName withViewController:drawer.menuController visited:visited];
        if (sceneId) {
            return sceneId;
        }
        sceneId = [self findSceneIdByModuleName:moduleName withViewController:drawer.contentController visited:visited];
        if (sceneId) {
            return sceneId;
        }
    }

    return nil;
}

- (nullable HBDViewController *)primaryViewController {
    UIWindow *targetWindow = [self mainWindow];
    return [self primaryViewControllerWithViewController:targetWindow.rootViewController];
}

- (HBDViewController *)primaryViewControllerWithViewController:(UIViewController *)vc {
    if (!vc) {
        return nil;
    }
    NSArray<UIViewController *> *layers = [self presentationLayersFromRoot:vc];
    for (NSInteger i = (NSInteger)layers.count - 1; i >= 0; i--) {
        UIViewController *layer = layers[(NSUInteger)i];
        if ([layer isKindOfClass:[UIAlertController class]]) {
            continue;
        }
        HBDViewController *primary = [self primaryViewControllerInHierarchy:layer];
        if (primary) {
            return primary;
        }
    }
    return nil;
}

- (nullable HBDViewController *)primaryViewControllerInHierarchy:(nullable UIViewController *)vc {
    if (!vc) {
        return nil;
    }
    NSString *layout = [self.navigatorRegistry layoutForViewController:vc];
    if (layout) {
        id<HBDNavigator> navigator = [self.navigatorRegistry navigatorForLayout:layout];
        return [navigator primaryViewControllerWithViewController:vc];
    }
    if ([vc isKindOfClass:[HBDViewController class]]) {
        return (HBDViewController *)vc;
    }
    if ([vc isKindOfClass:[UINavigationController class]]) {
        return [self primaryViewControllerInHierarchy:((UINavigationController *)vc).topViewController];
    }
    if ([vc isKindOfClass:[UITabBarController class]]) {
        return [self primaryViewControllerInHierarchy:((UITabBarController *)vc).selectedViewController];
    }
    return nil;
}

- (NSArray *)routeGraph {
    UIWindow *targetWindow = [self mainWindow];
    UIViewController *vc = targetWindow.rootViewController;
    if (!vc) {
        return @[];
    }
    NSDictionary *graph = [self routeGraphWithViewController:vc];
    NSMutableArray *root = [[NSMutableArray alloc] init];
    if (graph) {
        [root addObject:graph];
    }
    [root addObjectsFromArray:[self presentedGraphsWithRootViewController:vc]];
    return root;
}

- (NSArray *)presentedGraphsWithRootViewController:(UIViewController *)vc {
    NSMutableArray *graphs = [[NSMutableArray alloc] init];
    UIViewController *presented = vc.presentedViewController;
    while (presented && !presented.isBeingDismissed && ![presented isKindOfClass:[UIAlertController class]]) {
        NSDictionary *graph = [self routeGraphWithViewController:presented];
        if (graph) {
            [graphs addObject:graph];
        }
        presented = presented.presentedViewController;
    }
    return graphs;
}

- (NSDictionary *)routeGraphWithViewController:(UIViewController *)vc {
    NSString *layout = [self.navigatorRegistry layoutForViewController:vc];
    if (layout) {
        id<HBDNavigator> navigator = [self.navigatorRegistry navigatorForLayout:layout];
        return [navigator routeGraphWithViewController:vc];
    }
    return nil;
}

- (void)handleNavigationWithViewController:(UIViewController *)vc action:(NSString *)action extras:(NSDictionary *)extras completion:(HBDDispatchCompletion)completion {
    id<HBDNavigator> navigator = [self.navigatorRegistry navigatorForAction:action];
    if (!navigator) {
        RCTLogInfo(@"[Navigation] Can't find a navigator that can handle action '%@'", action);
        completion(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, [NSString stringWithFormat:@"No navigator registered for action: %@", action]));
        return;
    }
    [navigator handleNavigationWithViewController:vc action:action extras:extras completion:completion];
}

- (NSDictionary *)removalPlanWithSceneId:(NSString *)sceneId action:(NSString *)action extras:(NSDictionary *)extras {
    UIViewController *vc = [self viewControllerBySceneId:sceneId];
    if (!vc) {
        return HBDRemovalPlan(HBDDispatchCodeSceneNotFound, @[], nil, nil);
    }
    id<HBDNavigator> navigator = [self.navigatorRegistry navigatorForAction:action];
    if (!navigator) {
        return HBDRemovalPlan(HBDDispatchCodeInvalidAction, @[], nil, nil);
    }
    if ([navigator respondsToSelector:@selector(removalPlanWithViewController:action:extras:)]) {
        NSDictionary *plan = [navigator removalPlanWithViewController:vc action:action extras:extras ?: @{}];
        if (plan) {
            return plan;
        }
    }
    return HBDRemovalPlan(@"noop", @[], nil, nil);
}

- (void)registerNavigator:(id<HBDNavigator>)navigator {
    [self.navigatorRegistry registerNavigator:navigator];
}

@end
