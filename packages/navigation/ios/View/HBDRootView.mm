#import "HBDRootView.h"

#import <React/RCTConstants.h>
#import <React/RCTDefines.h>
#import <React/RCTSurface.h>
#import <React/RCTSurfaceDelegate.h>
#import <React/RCTSurfaceView.h>
#import <React/RCTUtils.h>

@protocol HBDParagraphComponentViewProtocol <NSObject>

@property (nonatomic, strong, readonly, nullable) UIView *contentView;
@property (nonatomic, readonly, nullable) NSAttributedString *attributedText;

@end

@interface HBDParagraphViewState : NSObject

@property (nonatomic, assign) UIViewContentMode contentMode;
@property (nonatomic, assign) BOOL clipsToBounds;

@end

@implementation HBDParagraphViewState
@end

static Class HBDParagraphComponentViewClass(void) {
	static Class paragraphClass = Nil;
	static dispatch_once_t onceToken;
	dispatch_once(&onceToken, ^{
		paragraphClass = NSClassFromString(@"RCTParagraphComponentView");
	});
	return paragraphClass;
}

static UIViewContentMode HBDContentModeForParagraphView(UIView *paragraphView) {
	NSAttributedString *attributedText = nil;
	if ([paragraphView respondsToSelector:@selector(attributedText)]) {
		attributedText = ((id<HBDParagraphComponentViewProtocol>)paragraphView).attributedText;
	}
	NSTextAlignment alignment = NSTextAlignmentNatural;
	if (attributedText.length > 0) {
		NSParagraphStyle *paragraphStyle = [attributedText attribute:NSParagraphStyleAttributeName atIndex:0 effectiveRange:NULL];
		if (paragraphStyle) {
			alignment = paragraphStyle.alignment;
		}
	}
	switch (alignment) {
		case NSTextAlignmentCenter:
			return UIViewContentModeTop;
		case NSTextAlignmentRight:
			return UIViewContentModeTopRight;
		case NSTextAlignmentLeft:
		case NSTextAlignmentJustified:
			return UIViewContentModeTopLeft;
		case NSTextAlignmentNatural:
		default:
			return paragraphView.effectiveUserInterfaceLayoutDirection == UIUserInterfaceLayoutDirectionRightToLeft
				? UIViewContentModeTopRight
				: UIViewContentModeTopLeft;
	}
}

static void HBDRestoreParagraphViewStates(NSMapTable<UIView *, HBDParagraphViewState *> *savedStates) {
	if (savedStates.count == 0) {
		return;
	}
	[UIView performWithoutAnimation:^{
		for (UIView *textView in savedStates) {
			HBDParagraphViewState *state = [savedStates objectForKey:textView];
			if (state) {
				textView.contentMode = state.contentMode;
				textView.clipsToBounds = state.clipsToBounds;
			}
		}
		[savedStates removeAllObjects];
	}];
}

@interface HBDDeferredSurfaceStopper : NSObject <RCTSurfaceDelegate>

@property (nonatomic, strong, nullable) id<RCTSurfaceProtocol> surface;
@property (nonatomic, assign) BOOL finished;

+ (void)stopSurfaceWhenReady:(id<RCTSurfaceProtocol>)surface;

@end

@implementation HBDDeferredSurfaceStopper

+ (NSMutableSet<HBDDeferredSurfaceStopper *> *)activeStoppers {
	static NSMutableSet<HBDDeferredSurfaceStopper *> *stoppers = nil;
	static dispatch_once_t onceToken;
	dispatch_once(&onceToken, ^{
		stoppers = [NSMutableSet set];
	});
	return stoppers;
}

+ (void)stopSurfaceWhenReady:(id<RCTSurfaceProtocol>)surface {
	if (!surface) {
		return;
	}
	HBDDeferredSurfaceStopper *stopper = [[HBDDeferredSurfaceStopper alloc] init];
	stopper.surface = surface;
	NSMutableSet<HBDDeferredSurfaceStopper *> *active = [self activeStoppers];
	@synchronized (active) {
		[active addObject:stopper];
	}
	surface.delegate = stopper;

	// Re-check in case start() finished concurrently before delegate assignment.
	if (RCTSurfaceStageIsRunning(surface.stage)) {
		dispatch_async(dispatch_get_main_queue(), ^{
			[stopper finishAndStop:YES];
		});
		return;
	}

	dispatch_after(dispatch_time(DISPATCH_TIME_NOW, (int64_t)(5 * NSEC_PER_SEC)), dispatch_get_main_queue(), ^{
		[stopper finishAndStop:NO];
	});
}

- (void)finishAndStop:(BOOL)forceStop {
	id<RCTSurfaceProtocol> surface = nil;
	NSMutableSet<HBDDeferredSurfaceStopper *> *active = [HBDDeferredSurfaceStopper activeStoppers];
	@synchronized (active) {
		if (self.finished) {
			return;
		}
		self.finished = YES;
		surface = self.surface;
		self.surface = nil;
		[active removeObject:self];
	}
	if (!surface) {
		return;
	}
	if (surface.delegate == self) {
		surface.delegate = nil;
	}
	if (forceStop || RCTSurfaceStageIsRunning(surface.stage)) {
		[surface stop];
	}
}

- (void)surface:(__unused RCTSurface *)surface didChangeStage:(RCTSurfaceStage)stage {
	if (RCTSurfaceStageIsRunning(stage)) {
		dispatch_async(dispatch_get_main_queue(), ^{
			[self finishAndStop:YES];
		});
	}
}

@end

@interface HBDRootView ()

@property (nonatomic, assign) BOOL isSurfaceViewVisible;
@property (nonatomic, assign) RCTSurfaceSizeMeasureMode sizeMeasureMode;

@end

@implementation HBDRootView {
	UIView *_Nullable _surfaceView;
	RCTSurfaceStage _stage;
	NSUInteger _sizeTransitionDepth;
	NSMapTable<UIView *, HBDParagraphViewState *> *_savedParagraphStates;
}

RCT_NOT_IMPLEMENTED(-(instancetype)init)
RCT_NOT_IMPLEMENTED(-(instancetype)initWithFrame : (CGRect)frame)
RCT_NOT_IMPLEMENTED(-(nullable instancetype)initWithCoder : (NSCoder *)coder)

- (instancetype)initWithSurface:(id<RCTSurfaceProtocol>)surface {
	return [self initWithSurface:surface sizeMeasureMode:RCTSurfaceSizeMeasureModeWidthExact | RCTSurfaceSizeMeasureModeHeightExact];
}

- (instancetype)initWithSurface:(id<RCTSurfaceProtocol>)surface
				sizeMeasureMode:(RCTSurfaceSizeMeasureMode)sizeMeasureMode {
	if (self = [super initWithFrame:CGRectZero]) {
		_surface = surface;
		_sizeMeasureMode = sizeMeasureMode;
		_surface.delegate = self;
		_stage = surface.stage;
		_savedParagraphStates = [NSMapTable weakToStrongObjectsMapTable];
		[self _updateViews];
	}

	return self;
}

- (void)stopSurface {
	NSMapTable<UIView *, HBDParagraphViewState *> *savedStates = _savedParagraphStates;
	_savedParagraphStates = [NSMapTable weakToStrongObjectsMapTable];
	if (savedStates.count > 0) {
		if ([NSThread isMainThread]) {
			HBDRestoreParagraphViewStates(savedStates);
		} else {
			dispatch_async(dispatch_get_main_queue(), ^{
				HBDRestoreParagraphViewStates(savedStates);
			});
		}
	}

	id<RCTSurfaceProtocol> surface = _surface;
	_surface = nil;
	if (!surface) {
		return;
	}
	_isSurfaceViewVisible = NO;
	UIView *surfaceView = _surfaceView;
	_surfaceView = nil;
	if (surfaceView) {
		if ([NSThread isMainThread]) {
			[surfaceView removeFromSuperview];
		} else {
			dispatch_async(dispatch_get_main_queue(), ^{
				[surfaceView removeFromSuperview];
			});
		}
	}
	if (RCTSurfaceStageIsRunning(surface.stage)) {
		surface.delegate = nil;
		[surface stop];
	} else {
		[HBDDeferredSurfaceStopper stopSurfaceWhenReady:surface];
	}
}

- (void)dealloc {
	[self stopSurface];
}

- (NSDictionary *)appProperties {
	return _surface.properties;
}

- (void)setAppProperties:(NSDictionary *)appProperties {
	[_surface setProperties:appProperties];
}

- (void)layoutSubviews {
	[super layoutSubviews];

	CGSize minimumSize;
	CGSize maximumSize;

	RCTSurfaceMinimumSizeAndMaximumSizeFromSizeAndSizeMeasureMode(
	  self.bounds.size, _sizeMeasureMode, &minimumSize, &maximumSize);
	CGRect windowFrame = [self.window convertRect:self.frame fromView:self.superview];

	[_surface setMinimumSize:minimumSize maximumSize:maximumSize viewportOffset:windowFrame.origin];
	if (_sizeTransitionDepth > 0) {
		[self _prepareParagraphViewsForSizeTransition];
	}
}

- (void)prepareForSizeTransitionWithCoordinator:(id<UIViewControllerTransitionCoordinator>)coordinator {
	if (!coordinator || !coordinator.animated) {
		return;
	}

	_sizeTransitionDepth += 1;
	[self _prepareParagraphViewsForSizeTransition];

	__weak HBDRootView *weakSelf = self;
	[coordinator animateAlongsideTransition:^(__unused id<UIViewControllerTransitionCoordinatorContext> context) {
		HBDRootView *strongSelf = weakSelf;
		if (strongSelf) {
			[strongSelf _prepareParagraphViewsForSizeTransition];
		}
	} completion:^(__unused id<UIViewControllerTransitionCoordinatorContext> context) {
		HBDRootView *strongSelf = weakSelf;
		if (!strongSelf) {
			return;
		}
		if (strongSelf->_sizeTransitionDepth > 0) {
			strongSelf->_sizeTransitionDepth -= 1;
		}
		if (strongSelf->_sizeTransitionDepth == 0) {
			[strongSelf _restoreParagraphViewsAfterSizeTransition];
		}
	}];
}

- (void)_prepareParagraphViewsForSizeTransition {
	Class paragraphClass = HBDParagraphComponentViewClass();
	if (paragraphClass == Nil) {
		return;
	}
	[UIView performWithoutAnimation:^{
		[self _configureParagraphViewsInHierarchy:self paragraphClass:paragraphClass];
	}];
}

- (void)_configureParagraphViewsInHierarchy:(UIView *)view paragraphClass:(Class)paragraphClass {
	if ([view isKindOfClass:paragraphClass] && [view respondsToSelector:@selector(contentView)]) {
		UIView *textView = ((id<HBDParagraphComponentViewProtocol>)view).contentView;
		if ([textView isKindOfClass:[UIView class]]) {
			if ([_savedParagraphStates objectForKey:textView] == nil) {
				HBDParagraphViewState *state = [HBDParagraphViewState new];
				state.contentMode = textView.contentMode;
				state.clipsToBounds = textView.clipsToBounds;
				[_savedParagraphStates setObject:state forKey:textView];
			}
			textView.contentMode = HBDContentModeForParagraphView(view);
			textView.clipsToBounds = YES;
		}
	}
	for (UIView *subview in view.subviews) {
		[self _configureParagraphViewsInHierarchy:subview paragraphClass:paragraphClass];
	}
}

- (void)_restoreParagraphViewsAfterSizeTransition {
	HBDRestoreParagraphViewStates(_savedParagraphStates);
}

- (CGSize)intrinsicContentSize {
	if (RCTSurfaceStageIsPreparing(_stage)) {
		return CGSizeZero;
	}

	return _surface.intrinsicSize;
}

- (CGSize)sizeThatFits:(CGSize)size {
	if (RCTSurfaceStageIsPreparing(_stage)) {
		return CGSizeZero;
	}

	CGSize minimumSize;
	CGSize maximumSize;

	RCTSurfaceMinimumSizeAndMaximumSizeFromSizeAndSizeMeasureMode(size, _sizeMeasureMode, &minimumSize, &maximumSize);

	return [_surface sizeThatFitsMinimumSize:minimumSize maximumSize:maximumSize];
}

- (void)setStage:(RCTSurfaceStage)stage {
	if (stage == _stage) {
		return;
	}

	BOOL shouldInvalidateLayout = RCTSurfaceStageIsRunning(stage) != RCTSurfaceStageIsRunning(_stage) ||
	  RCTSurfaceStageIsPreparing(stage) != RCTSurfaceStageIsPreparing(_stage);

	_stage = stage;

	if (shouldInvalidateLayout) {
		[self _invalidateLayout];
		[self _updateViews];
	}
}

- (void)setSizeMeasureMode:(RCTSurfaceSizeMeasureMode)sizeMeasureMode {
	if (sizeMeasureMode == _sizeMeasureMode) {
		return;
	}

	_sizeMeasureMode = sizeMeasureMode;
	[self _invalidateLayout];
}


#pragma mark - isSurfaceViewVisible

- (void)setIsSurfaceViewVisible:(BOOL)visible {
	if (_isSurfaceViewVisible == visible) {
		return;
	}

	_isSurfaceViewVisible = visible;

	if (visible) {
		_surfaceView = _surface.view;
		_surfaceView.frame = self.bounds;
		_surfaceView.autoresizingMask = UIViewAutoresizingFlexibleWidth | UIViewAutoresizingFlexibleHeight;
		[self addSubview:_surfaceView];
	} else {
		[_surfaceView removeFromSuperview];
		_surfaceView = nil;
	}
}

#pragma mark - UITraitCollection updates

- (void)traitCollectionDidChange:(UITraitCollection *)previousTraitCollection {
	[super traitCollectionDidChange:previousTraitCollection];

	if (RCTSharedApplication().applicationState == UIApplicationStateBackground) {
		return;
	}

	[[NSNotificationCenter defaultCenter]
	  postNotificationName:RCTUserInterfaceStyleDidChangeNotification
					object:self
				  userInfo:@{
					RCTUserInterfaceStyleDidChangeNotificationTraitCollectionKey : self.traitCollection,
				  }];
}

#pragma mark - Private stuff

- (void)_invalidateLayout {
	[self invalidateIntrinsicContentSize];
	[self.superview setNeedsLayout];
}

- (void)_updateViews {
	self.isSurfaceViewVisible = _surface != nil && RCTSurfaceStageIsRunning(_stage);
}

- (void)didMoveToWindow {
	[super didMoveToWindow];
	[self _updateViews];
}

#pragma mark - RCTSurfaceDelegate

- (void)surface:(__unused RCTSurface *)surface didChangeStage:(RCTSurfaceStage)stage {
	RCTExecuteOnMainQueue(^{
		if (!self->_surface) {
			return;
		}
		[self setStage:stage];
	});
}

- (void)surface:(__unused RCTSurface *)surface didChangeIntrinsicSize:(__unused CGSize)intrinsicSize {
	RCTExecuteOnMainQueue(^{
		[self _invalidateLayout];
	});
}

@end
