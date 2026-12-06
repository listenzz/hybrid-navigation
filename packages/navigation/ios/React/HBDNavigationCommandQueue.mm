#import "HBDNavigationCommandQueue.h"

#import <React/RCTLog.h>

static const NSTimeInterval HBDCommandTimeoutSeconds = 3.0;
static const NSTimeInterval HBDSetRootTimeoutSeconds = 5.0;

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

@interface HBDNavigationCommandQueue ()

@property(nonatomic, strong) NSMutableArray<HBDReadyTask *> *viewHierarchyReadyTasks;
@property(nonatomic, assign) BOOL flushingViewHierarchyReadyTasks;
@property(nonatomic, strong) NSMutableArray<HBDNavigationCommand *> *commandQueue;
@property(nonatomic, assign) BOOL executingCommand;
@property(nonatomic, assign, readwrite) NSUInteger commandQueueGeneration;
@property(nonatomic, assign, readwrite) NSUInteger rootGeneration;
@property(nonatomic, strong, nullable) HBDNavigationCommand *activeCommand;
@property(nonatomic, assign, readwrite) NSUInteger activeCommandId;
@property(nonatomic, assign) NSUInteger nextCommandId;
@property(nonatomic, strong, nullable) dispatch_source_t activeTimeoutTimer;

@end

@implementation HBDNavigationCommandQueue

- (instancetype)init {
    if (self = [super init]) {
        _viewHierarchyReadyTasks = [NSMutableArray array];
        _commandQueue = [NSMutableArray array];
    }
    return self;
}

- (void)dealloc {
    [self cancelActiveTimeoutTimer];
}

- (NSUInteger)nextRootGeneration {
    self.rootGeneration += 1;
    return self.rootGeneration;
}

- (BOOL)hasQueuedSetRoot {
    if (self.activeCommand && self.activeCommand.type == HBDCommandTypeSetRoot) {
        return YES;
    }
    for (HBDNavigationCommand *command in self.commandQueue) {
        if (command.type == HBDCommandTypeSetRoot) {
            return YES;
        }
    }
    return NO;
}

- (void)setViewHierarchyReady:(BOOL)viewHierarchyReady {
    _viewHierarchyReady = viewHierarchyReady;
    if (viewHierarchyReady) {
        [self flushViewHierarchyReadyTasks];
    }
}

- (void)runWhenViewHierarchyReady:(dispatch_block_t)task onCancelled:(nullable dispatch_block_t)onCancelled {
    if (!task) {
        return;
    }
    if (self.isViewHierarchyReady || !self.hasQueuedSetRoot) {
        task();
        return;
    }
    HBDReadyTask *entry = [HBDReadyTask new];
    entry.task = task;
    entry.onCancelled = onCancelled;
    [self.viewHierarchyReadyTasks addObject:entry];
}

- (void)cancelViewHierarchyReadyTasks {
    NSArray<HBDReadyTask *> *pendingReadyTasks = [self.viewHierarchyReadyTasks copy];
    [self.viewHierarchyReadyTasks removeAllObjects];
    for (HBDReadyTask *entry in pendingReadyTasks) {
        if (entry.onCancelled) {
            entry.onCancelled();
        }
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
    [self drain];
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
    [self drain];
}

- (void)cancelActiveTimeoutTimer {
    if (self.activeTimeoutTimer) {
        dispatch_source_cancel(self.activeTimeoutTimer);
        self.activeTimeoutTimer = nil;
    }
}

- (void)startTimeoutTimerWithDuration:(NSTimeInterval)seconds handler:(dispatch_block_t)handler {
    [self cancelActiveTimeoutTimer];
    dispatch_source_t timer = dispatch_source_create(DISPATCH_SOURCE_TYPE_TIMER, 0, 0, dispatch_get_main_queue());
    dispatch_source_set_timer(
        timer,
        dispatch_time(DISPATCH_TIME_NOW, (int64_t)(seconds * NSEC_PER_SEC)),
        DISPATCH_TIME_FOREVER,
        (uint64_t)(0.05 * NSEC_PER_SEC)
    );
    dispatch_source_set_event_handler(timer, handler);
    self.activeTimeoutTimer = timer;
    dispatch_resume(timer);
}

- (void)drain {
    if (self.executingCommand || self.commandQueue.count == 0) {
        return;
    }

    id<HBDNavigationCommandQueueDelegate> delegate = self.delegate;
    if (!delegate) {
        return;
    }

    HBDNavigationCommand *peek = self.commandQueue.firstObject;
    if (peek.type == HBDCommandTypeSetRoot &&
        (![delegate commandQueueIsReactModuleRegisterCompleted:self] ||
         ![delegate commandQueueCanInstallRoot:self])) {
        return;
    }

    HBDNavigationCommand *command = self.commandQueue.firstObject;
    [self.commandQueue removeObjectAtIndex:0];
    self.executingCommand = YES;
    self.activeCommand = command;
    self.activeCommandId = ++self.nextCommandId;

    NSUInteger generation = self.commandQueueGeneration;
    __block BOOL completed = NO;
    __weak HBDNavigationCommandQueue *weakSelf = self;
    HBDDispatchCompletion finishCommand = ^(NSDictionary *result) {
        HBDNavigationCommandQueue *strongSelf = weakSelf;
        if (!strongSelf || completed) {
            return;
        }
        completed = YES;
        [strongSelf cancelActiveTimeoutTimer];
        HBDDispatchCompletion callback = command.completion;
        command.completion = nil;
        if (strongSelf.activeCommand == command) {
            strongSelf.activeCommand = nil;
            strongSelf.activeCommandId = 0;
        }
        if (generation != strongSelf.commandQueueGeneration) {
            return;
        }
        NSDictionary *resolvedResult = result ?: HBDDispatchResultFail(HBDDispatchCodeInvalidAction, nil);
        if (command.type == HBDCommandTypeSetRoot && ![resolvedResult[@"ok"] boolValue]) {
            id<HBDNavigationCommandQueueDelegate> currentDelegate = strongSelf.delegate;
            if (currentDelegate && [currentDelegate commandQueueHasInstalledRoot:strongSelf]) {
                if (!strongSelf.hasQueuedSetRoot) {
                    strongSelf.viewHierarchyReady = YES;
                }
            } else {
                [strongSelf cancelViewHierarchyReadyTasks];
            }
        }
        if (callback) {
            callback(resolvedResult);
        }
        strongSelf.executingCommand = NO;
        if (strongSelf.commandQueue.count > 0) {
            dispatch_async(dispatch_get_main_queue(), ^{
                [strongSelf drain];
            });
        }
    };

    if (command.type == HBDCommandTypeSetRoot) {
        [self startTimeoutTimerWithDuration:HBDSetRootTimeoutSeconds handler:^{
            HBDNavigationCommandQueue *strongSelf = weakSelf;
            if (!strongSelf) {
                return;
            }
            if (!completed && generation == strongSelf.commandQueueGeneration) {
                RCTLogWarn(@"[Navigation] setRoot command timed out, unlocking command queue.");
                [strongSelf nextRootGeneration];
                finishCommand(HBDDispatchResultFail(HBDDispatchCodeNotReady, @"setRoot command timed out."));
            }
        }];
        [delegate commandQueue:self executeSetRootWithLayout:command.layout ?: @{} completion:finishCommand];
        return;
    }

    if (![delegate commandQueueIsReactModuleRegisterCompleted:self]) {
        finishCommand(HBDDispatchResultFail(HBDDispatchCodeNotReady, @"React module registration is not completed."));
        return;
    }

    if ([delegate commandQueueHasRootLayout:self] && !self.isViewHierarchyReady) {
        finishCommand(HBDDispatchResultFail(HBDDispatchCodeNotReady, @"View hierarchy is not ready."));
        return;
    }

    [self startTimeoutTimerWithDuration:HBDCommandTimeoutSeconds handler:^{
        HBDNavigationCommandQueue *strongSelf = weakSelf;
        if (!strongSelf) {
            return;
        }
        if (!completed && generation == strongSelf.commandQueueGeneration) {
            id<HBDNavigationCommandQueueDelegate> currentDelegate = strongSelf.delegate;
            if (currentDelegate && [currentDelegate commandQueueHasInteractiveTransition:strongSelf]) {
                RCTLogWarn(@"[Navigation] Navigation command timed out while an interactive transition is active. action=%@", command.action ?: @"");
            } else {
                RCTLogWarn(@"[Navigation] Navigation command timed out, unlocking command queue. action=%@", command.action ?: @"");
            }
            finishCommand(HBDDispatchResultFail(HBDDispatchCodeNotReady, @"Navigation command timed out."));
        }
    }];

    [delegate commandQueue:self
        executeDispatchWithSceneId:command.sceneId ?: @""
                            action:command.action ?: @""
                            extras:command.extras ?: @{}
                        completion:finishCommand];
}

- (void)supersedeAllCommandsWithReason:(NSString *)reason {
    [self abortCommandsWithResult:HBDDispatchResultFail(HBDDispatchCodeSuperseded, reason)
                 cancelReadyTasks:NO
               bumpRootGeneration:NO];
}

- (void)invalidateWithReason:(NSString *)reason {
    [self abortCommandsWithResult:HBDDispatchResultFail(HBDDispatchCodeHostUnavailable, reason)
                 cancelReadyTasks:YES
               bumpRootGeneration:YES];
}

- (void)abortCommandsWithResult:(NSDictionary *)failure
               cancelReadyTasks:(BOOL)cancelReady
             bumpRootGeneration:(BOOL)bumpRootGeneration {
    [self cancelActiveTimeoutTimer];
    self.commandQueueGeneration += 1;
    if (bumpRootGeneration) {
        self.rootGeneration += 1;
    }
    self.executingCommand = NO;
    self.activeCommandId = 0;

    HBDNavigationCommand *activeCommand = self.activeCommand;
    self.activeCommand = nil;
    NSArray<HBDNavigationCommand *> *pendingCommands = [self.commandQueue copy];
    [self.commandQueue removeAllObjects];
    self.viewHierarchyReady = NO;

    if (activeCommand) {
        HBDDispatchCompletion completion = activeCommand.completion;
        activeCommand.completion = nil;
        if (completion) {
            completion(failure);
        }
    }
    for (HBDNavigationCommand *command in pendingCommands) {
        HBDDispatchCompletion completion = command.completion;
        command.completion = nil;
        if (completion) {
            completion(failure);
        }
    }
    if (cancelReady) {
        [self cancelViewHierarchyReadyTasks];
    }
}

@end
