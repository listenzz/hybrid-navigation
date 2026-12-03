#import "HBDReactBridgeManager.h"

#import "HBDGlobalStyle.h"
#import "HBDNativeEvent.h"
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
const NSInteger HBDResultBlock = -2;

static const NSTimeInterval HBDCommandTimeoutSeconds = 3.0;

typedef NS_ENUM(NSInteger, HBDCommandType) {
    HBDCommandTypeDispatch,
    HBDCommandTypeSetRoot,
};

@interface HBDNavigationCommand : NSObject
@property(nonatomic, assign) HBDCommandType type;
@property(nonatomic, copy, nullable) NSString *sceneId;
@property(nonatomic, copy, nullable) NSString *action;
@property(nonatomic, copy, nullable) NSDictionary *extras;
@property(nonatomic, copy, nullable) NSDictionary *layout;
@property(nonatomic, copy, nullable) HBDDispatchCompletion completion;
@end

@implementation HBDNavigationCommand
@end

@interface HBDReadyTask : NSObject
@property(nonatomic, copy) dispatch_block_t task;
@property(nonatomic, copy, nullable) dispatch_block_t onCancelled;
@end

@implementation HBDReadyTask
@end

@interface HBDReactBridgeManager ()

@property(nonatomic, strong) NSMutableDictionary *nativeModules;
@property(nonatomic, strong) NSMutableDictionary *reactModules;
@property(nonatomic, assign, readwrite, getter=isReactModuleRegisterCompleted) BOOL reactModuleRegisterCompleted;
@property(nonatomic, strong) HBDNavigatorRegistry *navigatorRegistry;

@property(nonatomic, strong, nullable) UIWindow *window;
@property(nonatomic, strong) NSMutableArray<HBDReadyTask *> *viewHierarchyReadyTasks;
@property(nonatomic, assign) BOOL flushingViewHierarchyReadyTasks;
@property(nonatomic, strong) NSMutableArray<HBDNavigationCommand *> *commandQueue;
@property(nonatomic, strong) NSMapTable<NSString *, UIViewController *> *prewarmingViewControllers;
@property(nonatomic, assign) BOOL executingCommand;
@property(nonatomic, assign) NSUInteger commandQueueGeneration;
@property(nonatomic, assign, readwrite) NSUInteger rootGeneration;
@property(nonatomic, strong, nullable) HBDNavigationCommand *activeCommand;
@property(nonatomic, assign, readwrite) NSUInteger activeCommandId;
@property(nonatomic, assign) NSUInteger nextCommandId;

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
        _viewHierarchyReadyTasks = [NSMutableArray array];
        _commandQueue = [NSMutableArray array];
        _prewarmingViewControllers = [NSMapTable strongToWeakObjectsMapTable];
    }
    return self;
}

- (void)setGlobalStyle:(HBDGlobalStyle *)globalStyle {
    _globalStyle = globalStyle ?: [[HBDGlobalStyle alloc] initWithOptions:@{}];
    [self applyGlobalStyleToHierarchy];
}

#pragma mark - Window Resolution

- (nullable UIWindow *)mainWindow {
    if (self.window) {
        return self.window;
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
                return delegateWindow;
            }
        }
        if (@available(iOS 15.0, *)) {
            if (windowScene.keyWindow) {
                return windowScene.keyWindow;
            }
        }
        for (UIWindow *window in windowScene.windows) {
            if (window.isKeyWindow) {
                return window;
            }
        }
        if (windowScene.windows.firstObject) {
            return windowScene.windows.firstObject;
        }
        UIWindow *newWindow = [[UIWindow alloc] initWithWindowScene:windowScene];
        newWindow.backgroundColor = UIColor.whiteColor;
        if ([sceneDelegate respondsToSelector:@selector(setWindow:)]) {
            [(id<UIWindowSceneDelegate>)sceneDelegate setWindow:newWindow];
        }
        return newWindow;
    }

    id<UIApplicationDelegate> appDelegate = RCTSharedApplication().delegate;
    UIWindow *appWindow = [appDelegate respondsToSelector:@selector(window)] ? appDelegate.window : nil;
    if (!appWindow) {
        appWindow = [[UIWindow alloc] initWithFrame:[UIScreen mainScreen].bounds];
        appWindow.backgroundColor = UIColor.whiteColor;
        if ([appDelegate respondsToSelector:@selector(setWindow:)]) {
            appDelegate.window = appWindow;
        }
    }
    return appWindow;
}

#pragma mark - Readiness Gate & Command Queue

- (void)setViewHierarchyReady:(BOOL)viewHierarchyReady {
    _viewHierarchyReady = viewHierarchyReady;
    if (viewHierarchyReady) {
        [self flushViewHierarchyReadyTasks];
    }
}

- (void)runWhenViewHierarchyReady:(dispatch_block_t)task {
    [self runWhenViewHierarchyReady:task onCancelled:nil];
}

- (void)runWhenViewHierarchyReady:(dispatch_block_t)task onCancelled:(nullable dispatch_block_t)onCancelled {
    if (!task) {
        return;
    }
    HBDReadyTask *entry = [HBDReadyTask new];
    entry.task = task;
    entry.onCancelled = onCancelled;
    [self.viewHierarchyReadyTasks addObject:entry];
    if (self.isViewHierarchyReady) {
        [self flushViewHierarchyReadyTasks];
    }
}

- (void)flushViewHierarchyReadyTasks {
    if (!self.isViewHierarchyReady || self.flushingViewHierarchyReadyTasks) {
        return;
    }

    self.flushingViewHierarchyReadyTasks = YES;
    while (self.isViewHierarchyReady && self.viewHierarchyReadyTasks.count > 0) {
        HBDReadyTask *entry = self.viewHierarchyReadyTasks.firstObject;
        [self.viewHierarchyReadyTasks removeObjectAtIndex:0];
        if (entry.task) {
            entry.task();
        }
    }
    self.flushingViewHierarchyReadyTasks = NO;
}

- (void)enqueueNavigationWithSceneId:(NSString *)sceneId
                              action:(NSString *)action
                              extras:(NSDictionary *)extras
                          completion:(nullable HBDDispatchCompletion)completion {
    HBDNavigationCommand *command = [HBDNavigationCommand new];
    command.type = HBDCommandTypeDispatch;
    command.sceneId = sceneId;
    command.action = action;
    command.extras = extras;
    command.completion = completion;
    [self.commandQueue addObject:command];
    [self drainCommandQueue];
}

- (void)enqueueSetRootWithLayout:(NSDictionary *)layout completion:(nullable HBDDispatchCompletion)completion {
    NSArray<HBDNavigationCommand *> *superseded = [self.commandQueue copy];
    [self.commandQueue removeAllObjects];
    for (HBDNavigationCommand *cmd in superseded) {
        if (cmd.completion) {
            HBDDispatchCompletion cb = cmd.completion;
            cmd.completion = nil;
            cb(HBDDispatchResultFail(HBDDispatchCodeSuperseded, @"Navigation command was superseded by a newer setRoot call."));
        }
    }

    HBDNavigationCommand *command = [HBDNavigationCommand new];
    command.type = HBDCommandTypeSetRoot;
    command.layout = layout;
    command.completion = completion;
    [self.commandQueue addObject:command];
    [self drainCommandQueue];
}

- (void)drainCommandQueue {
    if (self.executingCommand || self.commandQueue.count == 0) {
        return;
    }

    HBDNavigationCommand *peek = self.commandQueue.firstObject;
    if (peek.type == HBDCommandTypeSetRoot && !self.isReactModuleRegisterCompleted) {
        return;
    }

    HBDNavigationCommand *command = self.commandQueue.firstObject;
    [self.commandQueue removeObjectAtIndex:0];
    self.executingCommand = YES;
    self.activeCommand = command;
    self.activeCommandId = ++self.nextCommandId;

    NSUInteger generation = self.commandQueueGeneration;
    __block BOOL completed = NO;
    HBDDispatchCompletion finishCommand = ^(NSDictionary *result) {
        if (completed) {
            return;
        }
        completed = YES;
        HBDDispatchCompletion callback = command.completion;
        command.completion = nil;
        if (self.activeCommand == command) {
            self.activeCommand = nil;
            self.activeCommandId = 0;
        }
        if (generation != self.commandQueueGeneration) {
            return;
        }
        if (callback) {
            callback(result ?: HBDDispatchResultFail(HBDDispatchCodeInvalidAction, nil));
        }
        self.executingCommand = NO;
        dispatch_async(dispatch_get_main_queue(), ^{
            [self drainCommandQueue];
        });
    };

    dispatch_after(dispatch_time(DISPATCH_TIME_NOW, (int64_t)(HBDCommandTimeoutSeconds * NSEC_PER_SEC)), dispatch_get_main_queue(), ^{
        if (!completed && generation == self.commandQueueGeneration) {
            RCTLogWarn(@"[Navigation] Navigation command timed out, unlocking command queue. action=%@", command.action ?: @"setRoot");
            if (command.type == HBDCommandTypeSetRoot) {
                self.rootGeneration += 1;
                if (self.didSetRoot == finishCommand) {
                    self.didSetRoot = NULL;
                }
            }
            finishCommand(HBDDispatchResultFail(HBDDispatchCodeNotReady, @"Navigation command timed out."));
        }
    });

    if (command.type == HBDCommandTypeSetRoot) {
        UIViewController *vc = [self viewControllerWithLayout:command.layout];
        if (!vc) {
            RCTLogError(@"[Navigation] 无法创建 ViewController for layout: %@", command.layout);
            finishCommand(HBDDispatchResultFail(HBDDispatchCodeInvalidAction, @"Unable to create ViewController for layout."));
            return;
        }
        if (![self mainWindow]) {
            finishCommand(HBDDispatchResultFail(HBDDispatchCodeHostUnavailable, @"Navigation host window is unavailable."));
            return;
        }
        self.viewHierarchyReady = NO;
        [self.prewarmingViewControllers removeAllObjects];
        self.hasRootLayout = YES;
        if (self.didSetRoot) {
            self.didSetRoot(HBDDispatchResultFail(HBDDispatchCodeSuperseded, @"setRoot was superseded by a newer call."));
        }
        self.didSetRoot = finishCommand;
        [self setRootViewController:vc];
        return;
    }

    UIViewController *vc = [self viewControllerBySceneId:command.sceneId];
    if (!vc) {
        RCTLogInfo(@"[Navigation] Can't find target scene for action: %@", command.action);
        finishCommand(HBDDispatchResultFail(HBDDispatchCodeSceneNotFound, [NSString stringWithFormat:@"Can't find target scene for action: %@", command.action]));
        return;
    }

    [self handleNavigationWithViewController:vc action:command.action extras:command.extras completion:finishCommand];
}

- (void)setRootViewController:(UIViewController *)rootViewController {
    NSUInteger generation = self.commandQueueGeneration;
    NSUInteger rootGen = ++self.rootGeneration;
    UIWindow *targetWindow = [self mainWindow];
    if (!targetWindow) {
        HBDDispatchCompletion didSetRoot = self.didSetRoot;
        self.didSetRoot = NULL;
        if (didSetRoot) {
            didSetRoot(HBDDispatchResultFail(HBDDispatchCodeHostUnavailable, @"Navigation host window is unavailable."));
        }
        return;
    }

    UIViewController *presentedViewController = targetWindow.rootViewController.presentedViewController;
    if (presentedViewController && !presentedViewController.isBeingDismissed) {
        [targetWindow.rootViewController dismissViewControllerAnimated:NO completion:^{
            if (generation != self.commandQueueGeneration || rootGen != self.rootGeneration) {
                return;
            }
            [self performSetRootViewController:rootViewController onWindow:targetWindow animated:NO rootGeneration:rootGen];
        }];
    } else {
        [self performSetRootViewController:rootViewController onWindow:targetWindow animated:YES rootGeneration:rootGen];
    }
}

- (void)performSetRootViewController:(UIViewController *)rootViewController
                            onWindow:(UIWindow *)targetWindow
                            animated:(BOOL)animated
                      rootGeneration:(NSUInteger)rootGen {
    NSUInteger generation = self.commandQueueGeneration;
    [[HBDNativeEvent getInstance] emitWillSetRoot];
    void (^applyRoot)(void) = ^{
        targetWindow.rootViewController = rootViewController;
        targetWindow.windowLevel = UIWindowLevelNormal;
        if (!targetWindow.isKeyWindow) {
            [targetWindow makeKeyAndVisible];
        }
    };
    void (^completeRoot)(void) = ^{
        if (generation != self.commandQueueGeneration || rootGen != self.rootGeneration) {
            return;
        }
        HBDDispatchCompletion didSetRoot = self.didSetRoot;
        self.didSetRoot = NULL;
        self.viewHierarchyReady = YES;
        if (didSetRoot) {
            didSetRoot(HBDDispatchResultOk());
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

- (void)invalidate {
    RCTLogInfo(@"[Navigation] HBDReactBridgeManager#invalidate");
    [NSObject cancelPreviousPerformRequestsWithTarget:self];

    [[NSNotificationCenter defaultCenter] postNotificationName:HBDReactBridgeWillReloadNotification object:self];

    self.commandQueueGeneration += 1;
    self.rootGeneration += 1;
    self.executingCommand = NO;
    self.activeCommandId = 0;

    HBDNavigationCommand *activeCommand = self.activeCommand;
    self.activeCommand = nil;
    NSArray<HBDNavigationCommand *> *pendingCommands = [self.commandQueue copy];
    [self.commandQueue removeAllObjects];
    HBDDispatchCompletion didSetRoot = self.didSetRoot;
    self.didSetRoot = NULL;
    NSArray<HBDReadyTask *> *pendingReadyTasks = [self.viewHierarchyReadyTasks copy];
    [self.viewHierarchyReadyTasks removeAllObjects];
    self.viewHierarchyReady = NO;
    [self.prewarmingViewControllers removeAllObjects];

    NSDictionary *unavailable = HBDDispatchResultFail(HBDDispatchCodeHostUnavailable, @"Navigation host was invalidated.");
    if (activeCommand) {
        HBDDispatchCompletion completion = activeCommand.completion;
        activeCommand.completion = nil;
        if (completion) {
            completion(unavailable);
        }
    } else if (didSetRoot) {
        didSetRoot(unavailable);
    }
    for (HBDNavigationCommand *command in pendingCommands) {
        HBDDispatchCompletion completion = command.completion;
        command.completion = nil;
        if (completion) {
            completion(unavailable);
        }
    }
    for (HBDReadyTask *entry in pendingReadyTasks) {
        if (entry.onCancelled) {
            entry.onCancelled();
        }
    }

    NSArray<id<HBDNavigator>> *navigators = [self.navigatorRegistry allNavigators];
    for (id<HBDNavigator> navigator in navigators) {
        [navigator invalidate];
    }

    self.reactModuleRegisterCompleted = NO;
}

#pragma mark - Global Style & Registry

- (void)applyGlobalStyleToHierarchy {
    UIWindow *targetWindow = self.window;
    if (!targetWindow.rootViewController) {
        return;
    }
    HBDGlobalStyle *style = self.globalStyle ?: [HBDGlobalStyle globalStyle];
    [self applyGlobalStyle:style toViewController:targetWindow.rootViewController];
}

- (void)applyGlobalStyle:(HBDGlobalStyle *)style toViewController:(UIViewController *)vc {
    if (!vc) {
        return;
    }
    if ([vc isKindOfClass:[HBDTabBarController class]]) {
        [(HBDTabBarController *)vc applyGlobalStyle:style];
    }
    for (UIViewController *child in vc.childViewControllers) {
        [self applyGlobalStyle:style toViewController:child];
    }
    UIViewController *presented = vc.presentedViewController;
    if (presented && presented != vc && !presented.isBeingDismissed) {
        [self applyGlobalStyle:style toViewController:presented];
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
    _reactModules[moduleName] = options;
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
    [self drainCommandQueue];
    if (self.delegate != nil) {
        [self.delegate reactModuleRegisterDidCompleted:self];
    }
    [[NSNotificationCenter defaultCenter] postNotificationName:HBDReactModuleRegistryDidCompletedNotification object:nil];
}

#pragma mark - ViewController Factory & Hierarchy Queries

- (UIViewController *)createViewControllerWithLayout:(NSDictionary *)layout {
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

- (HBDViewController *)viewControllerWithModuleName:(NSString *)moduleName props:(NSDictionary *)props options:(NSDictionary *)options {
    if (!self.isReactModuleRegisterCompleted) {
        @throw [NSException exceptionWithName:@"IllegalStateException" reason:@"React module hasn't register completed." userInfo:@{}];
    }

    if (!props) {
        props = @{};
    }

    if (!options) {
        options = @{};
    }

    if ([self hasReactModule:moduleName]) {
        NSDictionary *staticOptions = [self reactModuleOptions:moduleName];
        options = [HBDUtils mergeItem:options withTarget:staticOptions];
        return [[HBDReactViewController alloc] initWithModuleName:moduleName props:props options:options];
    } else {
        Class clazz = [self nativeModuleClass:moduleName];
        NSCAssert([self hasNativeModule:moduleName], @"Can't find module named with %@ , do you forget to register？", moduleName);
        return [[clazz alloc] initWithModuleName:moduleName props:props options:options];
    }
}

- (nullable UIViewController *)viewControllerBySceneId:(NSString *)sceneId {
    if (sceneId.length == 0) {
        return nil;
    }
    UIWindow *targetWindow = [self mainWindow];
    UIViewController *vc = [self viewControllerWithSceneId:sceneId viewController:targetWindow.rootViewController];
    if (vc) {
        return vc;
    }
    return [self.prewarmingViewControllers objectForKey:sceneId];
}

- (void)registerPrewarmingViewController:(UIViewController *)vc {
    NSString *sceneId = vc.hbd_sceneId;
    if (sceneId.length == 0) {
        return;
    }
    [self.prewarmingViewControllers setObject:vc forKey:sceneId];
}

- (void)unregisterPrewarmingViewController:(UIViewController *)vc {
    NSString *sceneId = vc.hbd_sceneId;
    if (sceneId.length == 0) {
        return;
    }
    if ([self.prewarmingViewControllers objectForKey:sceneId] == vc) {
        [self.prewarmingViewControllers removeObjectForKey:sceneId];
    }
}

- (nullable UIViewController *)viewControllerWithSceneId:(NSString *)sceneId viewController:(nullable UIViewController *)vc {
    if (!vc) {
        return nil;
    }
    if ([vc.hbd_sceneId isEqualToString:sceneId]) {
        return vc;
    }

    UIViewController *presentedViewController = vc.presentedViewController;
    if (presentedViewController && ![presentedViewController isBeingDismissed]) {
        UIViewController *target = [self viewControllerWithSceneId:sceneId viewController:presentedViewController];
        if (target) {
            return target;
        }
    }

    for (UIViewController *child in vc.childViewControllers) {
        UIViewController *target = [self viewControllerWithSceneId:sceneId viewController:child];
        if (target) {
            return target;
        }
    }

    return nil;
}

- (nullable NSString *)findSceneIdByModuleName:(NSString *)moduleName {
    UIWindow *targetWindow = [self mainWindow];
    if (!targetWindow.rootViewController) {
        return nil;
    }
    return [self findSceneIdByModuleName:moduleName withViewController:targetWindow.rootViewController];
}

- (nullable NSString *)findSceneIdByModuleName:(NSString *)moduleName withViewController:(nullable UIViewController *)vc {
    if (!vc) {
        return nil;
    }
    if ([vc isKindOfClass:[HBDViewController class]]) {
        HBDViewController *hbd = (HBDViewController *)vc;
        if ([moduleName isEqualToString:hbd.moduleName]) {
            return hbd.hbd_sceneId;
        }
    }

    UIViewController *presented = vc.presentedViewController;
    if (presented && vc != presented && !presented.isBeingDismissed) {
        NSString *sceneId = [self findSceneIdByModuleName:moduleName withViewController:presented];
        if (sceneId) {
            return sceneId;
        }
    }

    for (UIViewController *child in vc.childViewControllers) {
        NSString *sceneId = [self findSceneIdByModuleName:moduleName withViewController:child];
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
    UIViewController *presented = vc.presentedViewController;
    if (presented && !presented.beingDismissed && ![presented isKindOfClass:[UIAlertController class]]) {
        return [self primaryViewControllerWithViewController:presented];
    }

    NSString *layout = [self.navigatorRegistry layoutForViewController:vc];
    if (layout) {
        id<HBDNavigator> navigator = [self.navigatorRegistry navigatorForLayout:layout];
        return [navigator primaryViewControllerWithViewController:vc];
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

- (void)registerNavigator:(id<HBDNavigator>)navigator {
    [self.navigatorRegistry registerNavigator:navigator];
}

@end
