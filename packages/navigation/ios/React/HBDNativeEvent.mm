#import "HBDNativeEvent.h"
#import "HBDReactBridgeManager.h"
#import <ReactCommon/RCTHost.h>
#import <React/RCTLog.h>
#import <atomic>

@implementation HBDNativeEvent {
	std::atomic<bool> _eventEmitterReady;
	std::atomic<bool> _invalidated;
}

+ (NSString *)moduleName {
	return @"HBDNativeEvent";
}

- (instancetype)init {
	if (self = [super init]) {
		_eventEmitterReady.store(false, std::memory_order_relaxed);
		_invalidated.store(false, std::memory_order_relaxed);
	}
	return self;
}

- (std::shared_ptr<facebook::react::TurboModule>)getTurboModule:(const facebook::react::ObjCTurboModule::InitParams &)params {
	return std::make_shared<facebook::react::NativeEventSpecJSI>(params);
}

- (void)setEventEmitterCallback:(EventEmitterCallbackWrapper *)eventEmitterCallbackWrapper {
	[super setEventEmitterCallback:eventEmitterCallbackWrapper];
	_eventEmitterReady.store(true, std::memory_order_release);
}

- (BOOL)isEventEmitterReady {
	return _eventEmitterReady.load(std::memory_order_acquire) && !_invalidated.load(std::memory_order_acquire);
}

- (void)initialize {
	RCTLogInfo(@"[Navigation] HBDNativeEvent#initialize");
}

- (void)invalidate {
	RCTLogInfo(@"[Navigation] HBDNativeEvent#invalidate");
	_invalidated.store(true, std::memory_order_release);
}

+ (HBDNativeEvent *)getInstance {
	HBDReactBridgeManager *manager = [HBDReactBridgeManager get];
	RCTHost *rctHost = manager.rctHost;
	RCTModuleRegistry *moduleRegistry = [rctHost moduleRegistry];
	if (!moduleRegistry || ![moduleRegistry moduleIsInitialized:self.class]) {
		return nil;
	}
	id module = [moduleRegistry moduleForName:"HBDNativeEvent" lazilyLoadIfNecessary:NO];
	if (![module isKindOfClass:self.class]) {
		return nil;
	}
	HBDNativeEvent *emitter = (HBDNativeEvent *)module;
	if (![emitter isEventEmitterReady]) {
		return nil;
	}
	return emitter;
}

@end
