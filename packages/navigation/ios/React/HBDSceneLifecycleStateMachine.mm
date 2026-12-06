#import "HBDSceneLifecycleStateMachine.h"

NSString *HBDSceneLifecycleStateToString(HBDSceneLifecycleState state) {
    switch (state) {
        case HBDSceneLifecycleStateCreated:
            return @"created";
        case HBDSceneLifecycleStateVisible:
            return @"visible";
        case HBDSceneLifecycleStateInvisible:
            return @"invisible";
        case HBDSceneLifecycleStateDestroyed:
            return @"destroyed";
    }
}

@interface HBDSceneLifecycleStateMachine ()

@property(nonatomic, assign, readwrite) HBDSceneLifecycleState state;
@property(nonatomic, assign, readwrite, getter=isMounted) BOOL mounted;
@property(nonatomic, assign, readwrite, getter=isFirstRendered) BOOL firstRendered;
@property(nonatomic, assign) BOOL viewAppeared;
@property(nonatomic, assign) BOOL appearanceScheduled;
@property(nonatomic, assign) NSUInteger generation;

@end

@implementation HBDSceneLifecycleStateMachine

- (instancetype)init {
    if (self = [super init]) {
        _state = HBDSceneLifecycleStateCreated;
    }
    return self;
}

- (BOOL)isVisible {
    return self.state == HBDSceneLifecycleStateVisible;
}

- (void)markCovered {
    if (self.state == HBDSceneLifecycleStateDestroyed) {
        return;
    }
    self.generation += 1;
    self.appearanceScheduled = NO;
    if (self.state == HBDSceneLifecycleStateVisible) {
        [self transitionTo:HBDSceneLifecycleStateInvisible];
    }
}

- (void)syncVisibility {
    if (self.state == HBDSceneLifecycleStateDestroyed) {
        return;
    }
    [self scheduleVisibleIfReady];
}

- (void)markMounted {
    if (self.state == HBDSceneLifecycleStateDestroyed) {
        return;
    }
    self.mounted = YES;
    self.firstRendered = NO;
}

- (void)markFirstRenderComplete {
    if (self.state == HBDSceneLifecycleStateDestroyed || !self.mounted || self.firstRendered) {
        return;
    }
    self.firstRendered = YES;
    [self scheduleVisibleIfReady];
}

- (void)viewWillAppearWithInteractiveTransition:(BOOL)interactive {
    if (self.state == HBDSceneLifecycleStateDestroyed || interactive) {
        return;
    }
    self.viewAppeared = YES;
    [self scheduleVisibleIfReady];
}

- (void)viewDidAppear {
    if (self.state == HBDSceneLifecycleStateDestroyed) {
        return;
    }
    self.viewAppeared = YES;
    [self scheduleVisibleIfReady];
}

- (void)viewDidLayoutSubviews {
    if (self.state == HBDSceneLifecycleStateDestroyed) {
        return;
    }
    [self scheduleVisibleIfReady];
}

- (void)viewWillDisappearWithInteractiveTransition:(BOOL)interactive {
    if (self.state == HBDSceneLifecycleStateDestroyed || interactive) {
        return;
    }
    [self finishAppearance];
}

- (void)viewDidDisappear {
    if (self.state == HBDSceneLifecycleStateDestroyed) {
        return;
    }
    [self finishAppearance];
}

- (void)handleReload {
    if (self.state == HBDSceneLifecycleStateDestroyed) {
        return;
    }
    self.generation += 1;
    self.appearanceScheduled = NO;
    self.firstRendered = NO;
    if (self.state == HBDSceneLifecycleStateVisible) {
        [self transitionTo:HBDSceneLifecycleStateInvisible];
    }
}

- (void)markDestroyed {
    if (self.state == HBDSceneLifecycleStateDestroyed) {
        return;
    }
    self.generation += 1;
    self.appearanceScheduled = NO;
    self.viewAppeared = NO;
    if (self.state == HBDSceneLifecycleStateVisible) {
        [self transitionTo:HBDSceneLifecycleStateInvisible];
    }
    self.mounted = NO;
    self.firstRendered = NO;
    [self transitionTo:HBDSceneLifecycleStateDestroyed];
}

- (void)finishAppearance {
    self.viewAppeared = NO;
    self.generation += 1;
    self.appearanceScheduled = NO;
    if (self.state == HBDSceneLifecycleStateVisible) {
        [self transitionTo:HBDSceneLifecycleStateInvisible];
    }
}

- (void)scheduleVisibleIfReady {
    if (self.state == HBDSceneLifecycleStateDestroyed ||
        !self.mounted ||
        !self.firstRendered ||
        !self.viewAppeared ||
        self.state == HBDSceneLifecycleStateVisible ||
        self.appearanceScheduled) {
        return;
    }

    if (!self.readyForVisibleCheck) {
        [self transitionTo:HBDSceneLifecycleStateVisible];
        return;
    }

    if (!self.readyForVisibleCheck(NO)) {
        return;
    }

    self.appearanceScheduled = YES;
    NSUInteger generation = self.generation;
    __weak HBDSceneLifecycleStateMachine *weakSelf = self;
    dispatch_async(dispatch_get_main_queue(), ^{
        HBDSceneLifecycleStateMachine *strongSelf = weakSelf;
        if (!strongSelf || strongSelf.generation != generation) {
            return;
        }
        strongSelf.appearanceScheduled = NO;
        if (!strongSelf.mounted || !strongSelf.firstRendered || !strongSelf.viewAppeared ||
            strongSelf.state == HBDSceneLifecycleStateDestroyed ||
            strongSelf.state == HBDSceneLifecycleStateVisible) {
            return;
        }
        if (strongSelf.readyForVisibleCheck && !strongSelf.readyForVisibleCheck(YES)) {
            return;
        }
        [strongSelf transitionTo:HBDSceneLifecycleStateVisible];
    });
}

- (void)transitionTo:(HBDSceneLifecycleState)nextState {
    if (self.state == nextState) {
        return;
    }
    HBDSceneLifecycleState prevState = self.state;
    self.state = nextState;
    if (self.onStateChange) {
        self.onStateChange(prevState, nextState);
    }
}

@end
