#import "SnapshotBrowserModule.h"

#import <UIKit/UIKit.h>
#import <arpa/inet.h>
#import <netinet/in.h>
#import <sys/socket.h>
#import <unistd.h>

static const NSTimeInterval kSnapshotServerLifetimeSeconds = 30.0;

static void SendAllBytes(int fd, const uint8_t *bytes, size_t length) {
	size_t sentTotal = 0;
	while (sentTotal < length) {
		ssize_t written = send(fd, bytes + sentTotal, length - sentTotal, 0);
		if (written <= 0) {
			break;
		}
		sentTotal += (size_t)written;
	}
}

@implementation SnapshotBrowserModule {
	dispatch_queue_t _stateQueue;
	int _serverFd;
	uint64_t _generation;
	UIBackgroundTaskIdentifier _backgroundTaskId;
}

RCT_EXPORT_MODULE(SnapshotBrowser)

+ (BOOL)requiresMainQueueSetup {
	return NO;
}

- (instancetype)init {
	if (self = [super init]) {
		_stateQueue = dispatch_queue_create("tech.todoit.navigation.snapshot-browser", DISPATCH_QUEUE_SERIAL);
		_serverFd = -1;
		_generation = 0;
		_backgroundTaskId = UIBackgroundTaskInvalid;
	}
	return self;
}

- (void)dealloc {
	[self stopActiveServerLocked];
}

- (void)stopActiveServerLocked {
	if (_serverFd >= 0) {
		shutdown(_serverFd, SHUT_RDWR);
		close(_serverFd);
		_serverFd = -1;
	}
	UIBackgroundTaskIdentifier taskId = _backgroundTaskId;
	_backgroundTaskId = UIBackgroundTaskInvalid;
	if (taskId != UIBackgroundTaskInvalid) {
		dispatch_async(dispatch_get_main_queue(), ^{
			[[UIApplication sharedApplication] endBackgroundTask:taskId];
		});
	}
}

- (void)stopServerForGeneration:(uint64_t)generation {
	dispatch_async(_stateQueue, ^{
		if (self->_generation == generation) {
			[self stopActiveServerLocked];
		}
	});
}

RCT_EXPORT_METHOD(openHtml:(NSString *)html
                  resolver:(RCTPromiseResolveBlock)resolve
                  rejecter:(RCTPromiseRejectBlock)reject) {
	NSData *htmlData = [html dataUsingEncoding:NSUTF8StringEncoding];
	if (!htmlData) {
		reject(@"INVALID_HTML", @"Unable to encode snapshot HTML as UTF-8.", nil);
		return;
	}

	dispatch_async(_stateQueue, ^{
		[self stopActiveServerLocked];
		self->_generation += 1;
		uint64_t currentGen = self->_generation;

		int serverFd = socket(AF_INET, SOCK_STREAM, 0);
		if (serverFd < 0) {
			reject(@"SOCKET_ERROR", @"Unable to create local socket.", nil);
			return;
		}

		int reuse = 1;
		setsockopt(serverFd, SOL_SOCKET, SO_REUSEADDR, &reuse, sizeof(reuse));

		struct sockaddr_in addr;
		memset(&addr, 0, sizeof(addr));
		addr.sin_len = sizeof(addr);
		addr.sin_family = AF_INET;
		addr.sin_addr.s_addr = htonl(INADDR_LOOPBACK);
		addr.sin_port = 0;

		if (bind(serverFd, (struct sockaddr *)&addr, sizeof(addr)) != 0 || listen(serverFd, 8) != 0) {
			close(serverFd);
			reject(@"BIND_ERROR", @"Unable to bind local preview server.", nil);
			return;
		}

		struct sockaddr_in boundAddr;
		socklen_t boundLen = sizeof(boundAddr);
		if (getsockname(serverFd, (struct sockaddr *)&boundAddr, &boundLen) != 0) {
			close(serverFd);
			reject(@"PORT_ERROR", @"Unable to determine local preview port.", nil);
			return;
		}

		uint16_t port = ntohs(boundAddr.sin_port);
		self->_serverFd = serverFd;

		dispatch_async(dispatch_get_global_queue(QOS_CLASS_USER_INITIATED, 0), ^{
			while (YES) {
				int clientFd = accept(serverFd, NULL, NULL);
				if (clientFd < 0) {
					break;
				}

				int noSigPipe = 1;
				setsockopt(clientFd, SOL_SOCKET, SO_NOSIGPIPE, &noSigPipe, sizeof(noSigPipe));
				struct timeval timeout = { .tv_sec = 2, .tv_usec = 0 };
				setsockopt(clientFd, SOL_SOCKET, SO_RCVTIMEO, &timeout, sizeof(timeout));
				setsockopt(clientFd, SOL_SOCKET, SO_SNDTIMEO, &timeout, sizeof(timeout));

				char requestBuf[2048];
				ssize_t bytesRead = recv(clientFd, requestBuf, sizeof(requestBuf) - 1, 0);
				if (bytesRead > 0) {
					requestBuf[bytesRead] = '\0';
					NSString *requestLine = [[NSString alloc] initWithBytes:requestBuf
																	 length:(NSUInteger)bytesRead
																   encoding:NSUTF8StringEncoding];
					if (requestLine && [requestLine hasPrefix:@"GET /favicon.ico"]) {
						const char *noContent = "HTTP/1.1 204 No Content\r\nConnection: close\r\n\r\n";
						SendAllBytes(clientFd, (const uint8_t *)noContent, strlen(noContent));
					} else {
						NSString *headers = [NSString stringWithFormat:
							@"HTTP/1.1 200 OK\r\n"
							 "Content-Type: text/html; charset=utf-8\r\n"
							 "Content-Length: %lu\r\n"
							 "Cache-Control: no-store\r\n"
							 "Connection: close\r\n\r\n",
							(unsigned long)htmlData.length];
						NSData *headerData = [headers dataUsingEncoding:NSUTF8StringEncoding];
						SendAllBytes(clientFd, (const uint8_t *)headerData.bytes, headerData.length);
						SendAllBytes(clientFd, (const uint8_t *)htmlData.bytes, htmlData.length);
					}
				}
				close(clientFd);
			}
		});

		dispatch_after(
			dispatch_time(DISPATCH_TIME_NOW, (int64_t)(kSnapshotServerLifetimeSeconds * NSEC_PER_SEC)),
			self->_stateQueue,
			^{
				if (self->_generation == currentGen) {
					[self stopActiveServerLocked];
				}
			}
		);

		NSString *httpUrlString = [NSString stringWithFormat:@"http://127.0.0.1:%u/", port];
		NSString *chromeUrlString = [NSString stringWithFormat:@"googlechrome://127.0.0.1:%u/", port];

		dispatch_async(dispatch_get_main_queue(), ^{
			UIApplication *app = [UIApplication sharedApplication];
			UIBackgroundTaskIdentifier taskId = [app beginBackgroundTaskWithName:@"SnapshotBrowserServer" expirationHandler:^{
				[self stopServerForGeneration:currentGen];
			}];
			dispatch_async(self->_stateQueue, ^{
				if (self->_generation == currentGen) {
					self->_backgroundTaskId = taskId;
				} else if (taskId != UIBackgroundTaskInvalid) {
					dispatch_async(dispatch_get_main_queue(), ^{
						[app endBackgroundTask:taskId];
					});
				}
			});

			NSURL *chromeUrl = [NSURL URLWithString:chromeUrlString];
			NSURL *httpUrl = [NSURL URLWithString:httpUrlString];
			NSURL *targetUrl = (chromeUrl && [app canOpenURL:chromeUrl]) ? chromeUrl : httpUrl;

			[app openURL:targetUrl options:@{} completionHandler:^(BOOL success) {
				if (success) {
					resolve(httpUrlString);
				} else if (targetUrl != httpUrl && httpUrl != nil) {
					[app openURL:httpUrl options:@{} completionHandler:^(BOOL fallbackSuccess) {
						if (fallbackSuccess) {
							resolve(httpUrlString);
						} else {
							[self stopServerForGeneration:currentGen];
							reject(@"OPEN_FAILED", @"Unable to open snapshot in browser.", nil);
						}
					}];
				} else {
					[self stopServerForGeneration:currentGen];
					reject(@"OPEN_FAILED", @"Unable to open snapshot in browser.", nil);
				}
			}];
		});
	});
}

@end
