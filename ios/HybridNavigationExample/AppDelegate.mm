#import "AppDelegate.h"

#import <React-RCTAppDelegate/RCTDefaultReactNativeFactoryDelegate.h>
#import <React-RCTAppDelegate/RCTReactNativeFactory.h>
#import <ReactAppDependencyProvider/RCTAppDependencyProvider.h>

#import <React/RCTLinkingManager.h>
#import <React/RCTBundleURLProvider.h>
#import <React/RCTLog.h>
#import <React/RCTDevMenu.h>

#import <HybridNavigation/HybridNavigation.h>
#import <RNOverlay/RNOverlayModule.h>
#import "SnapshotBrowserModule.h"

@interface ReactNativeDelegate : RCTDefaultReactNativeFactoryDelegate

@property (weak, nonatomic) RCTRootViewFactory *rootViewFactory;

@end

#if DEBUG
static NSString *const kDefaultMetroPort = @"8085";
static NSString *const kDefaultMetroLocation = @"localhost:8085";

static NSString *HBDDefaultMetroLocation(void) {
#if TARGET_OS_SIMULATOR
	return kDefaultMetroLocation;
#else
	NSString *ipPath = [[NSBundle mainBundle] pathForResource:@"ip" ofType:@"txt"];
	if (ipPath.length > 0) {
		NSString *ip = [[NSString stringWithContentsOfFile:ipPath encoding:NSUTF8StringEncoding error:nil]
		    stringByTrimmingCharactersInSet:[NSCharacterSet whitespaceAndNewlineCharacterSet]];
		if (ip.length > 0) {
			if ([ip rangeOfString:@":"].location != NSNotFound) {
				return ip;
			}
			return [NSString stringWithFormat:@"%@:%@", ip, kDefaultMetroPort];
		}
	}
	return kDefaultMetroLocation;
#endif
}

static RCTBundleURLProvider *HBDDefaultBundleURLProvider(void) {
	RCTBundleURLProvider *settings = [RCTBundleURLProvider sharedSettings];
#if TARGET_OS_SIMULATOR
	if (settings.jsLocation.length == 0) {
		settings.jsLocation = kDefaultMetroLocation;
	}
#else
	if (settings.jsLocation.length == 0 || [settings.jsLocation isEqualToString:kDefaultMetroLocation]) {
		NSString *deviceLocation = HBDDefaultMetroLocation();
		if (deviceLocation.length > 0) {
			settings.jsLocation = deviceLocation;
		}
	}
#endif
	return settings;
}
#endif

@implementation ReactNativeDelegate

- (NSURL *)bundleURL {
#if DEBUG
	RCTBundleURLProvider *settings = HBDDefaultBundleURLProvider();
	NSString *packagerHost = settings.jsLocation.length > 0 ? settings.jsLocation : HBDDefaultMetroLocation();
	if (![RCTBundleURLProvider isPackagerRunning:packagerHost scheme:settings.packagerScheme]) {
		return [[NSBundle mainBundle] URLForResource:@"main" withExtension:@"jsbundle"];
	}
	return [RCTBundleURLProvider jsBundleURLForBundleRoot:@"index"
	                                         packagerHost:packagerHost
	                                       packagerScheme:settings.packagerScheme
	                                            enableDev:settings.enableDev
	                                   enableMinification:settings.enableMinification
	                                      inlineSourceMap:settings.inlineSourceMap
	                                          modulesOnly:NO
	                                            runModule:YES];
#else
	return [[NSBundle mainBundle] URLForResource:@"main" withExtension:@"jsbundle"];
#endif
}

- (Class)getModuleClassFromName:(const char *)name {
	NSString *moduleName = [NSString stringWithUTF8String:name];
	if ([moduleName isEqualToString:@"OverlayHost"]) {
		return [RNOverlayModule class];
	}
	if ([moduleName isEqualToString:@"SnapshotBrowser"]) {
		return [SnapshotBrowserModule class];
	}
	return [super getModuleClassFromName:name];
}

- (id<RCTTurboModule>)getModuleInstanceFromClass:(Class)moduleClass {
	if ([moduleClass instancesRespondToSelector:@selector(initWithHost:)]) {
		return [[moduleClass alloc] initWithHost:self.rootViewFactory.reactHost];
	}
	return [super getModuleInstanceFromClass:moduleClass];
}

@end


@interface AppDelegate ()

@property (strong, nonatomic) RCTRootViewFactory *rootViewFactory;
@property (strong, nonatomic) id<RCTReactNativeFactoryDelegate> reactNativeDelegate;
@property (strong, nonatomic) RCTReactNativeFactory *reactNativeFactory;

@end

@implementation AppDelegate

- (BOOL)application:(UIApplication *)application didFinishLaunchingWithOptions:(NSDictionary *)launchOptions {
    RCTSetLogThreshold(RCTLogLevelInfo);
#if DEBUG
	HBDDefaultBundleURLProvider();
#endif
	
	ReactNativeDelegate *delegate = [[ReactNativeDelegate alloc] init];
	RCTReactNativeFactory *factory = [[RCTReactNativeFactory alloc] initWithDelegate:delegate];
	delegate.dependencyProvider = [[RCTAppDependencyProvider alloc] init];
	
	
	self.reactNativeDelegate = delegate;
	self.reactNativeFactory = factory;
	self.rootViewFactory = factory.rootViewFactory;
	delegate.rootViewFactory = self.rootViewFactory;
	
	[self.rootViewFactory initializeReactHostWithLaunchOptions:launchOptions bundleConfiguration:[RCTBundleConfiguration defaultConfiguration] devMenuConfiguration:[RCTDevMenuConfiguration defaultConfiguration]];
	
	[[HBDReactBridgeManager get] installWithReactHost:self.rootViewFactory.reactHost];
   
    return YES;
}

- (UISceneConfiguration *)application:(UIApplication *)application configurationForConnectingSceneSession:(UISceneSession *)connectingSceneSession options:(UISceneConnectionOptions *)options {
    return [[UISceneConfiguration alloc] initWithName:@"Default Configuration" sessionRole:connectingSceneSession.role];
}

// iOS 9.x or newer
- (BOOL)application:(UIApplication *)application openURL:(NSURL *)url options:(NSDictionary<UIApplicationOpenURLOptionsKey,id> *)options {
    return [RCTLinkingManager application:application openURL:url options:options];
}

- (UIInterfaceOrientationMask)application:(UIApplication *)application supportedInterfaceOrientationsForWindow:(UIWindow *)window {
    return [[HBDOrientationCoordinator shared] supportedInterfaceOrientationsForWindow:window];
}


@end
