#import "HBDUtils.h"

#import <React/RCTConvert.h>
#import <React/RCTLog.h>

@implementation HBDUtils

+ (NSDictionary *)mergeItem:(NSDictionary *)item withTarget:(NSDictionary *)target {
    if (![target isKindOfClass:[NSDictionary class]]) {
        return [item isKindOfClass:[NSDictionary class]] ? [item copy] : @{};
    }
    if (![item isKindOfClass:[NSDictionary class]]) {
        return [target copy];
    }

    NSMutableDictionary *mutableTarget = [target mutableCopy];
    for (id key in [item allKeys]) {
        id obj = item[key];
        if (obj == nil) {
            continue;
        }
        if ([obj isKindOfClass:[NSDictionary class]]) {
            id subTarget = target[key];
            if ([subTarget isKindOfClass:[NSDictionary class]]) {
                mutableTarget[key] = [self mergeItem:obj withTarget:subTarget];
            } else {
                mutableTarget[key] = [obj copy];
            }
        } else if ([obj isKindOfClass:[NSArray class]]) {
            id targetArrayObj = target[key];
            NSArray *items = (NSArray *)obj;
            if ([targetArrayObj isKindOfClass:[NSArray class]]) {
                NSArray *array = (NSArray *)targetArrayObj;
                BOOL canMergeDicts = array.count == items.count;
                if (canMergeDicts) {
                    for (NSUInteger i = 0; i < items.count; i++) {
                        if (![items[i] isKindOfClass:[NSDictionary class]] || ![array[i] isKindOfClass:[NSDictionary class]]) {
                            canMergeDicts = NO;
                            break;
                        }
                    }
                }
                if (canMergeDicts) {
                    NSMutableArray *result = [NSMutableArray arrayWithCapacity:items.count];
                    for (NSUInteger i = 0; i < items.count; i++) {
                        [result addObject:[self mergeItem:items[i] withTarget:array[i]]];
                    }
                    mutableTarget[key] = [result copy];
                } else {
                    mutableTarget[key] = [items copy];
                }
            } else {
                mutableTarget[key] = [items copy];
            }
        } else {
            mutableTarget[key] = obj;
        }
    }

    return [mutableTarget copy];
}

+ (UIColor *)colorWithHexString:(NSString *)hexString {
    if (![hexString isKindOfClass:[NSString class]]) {
        return nil;
    }
    NSString *trimmed = [hexString stringByTrimmingCharactersInSet:[NSCharacterSet whitespaceAndNewlineCharacterSet]];
    NSString *colorString = [[trimmed stringByReplacingOccurrencesOfString:@"#" withString:@""] uppercaseString];
    CGFloat alpha = 1.0f, red = 0.0f, green = 0.0f, blue = 0.0f;
    BOOL valid = NO;
    switch ([colorString length]) {
        case 6: // #RRGGBB
            alpha = 1.0f;
            valid = [self parseColorComponent:&red from:colorString start:0 length:2]
                && [self parseColorComponent:&green from:colorString start:2 length:2]
                && [self parseColorComponent:&blue from:colorString start:4 length:2];
            break;
        case 8: // #AARRGGBB
            valid = [self parseColorComponent:&alpha from:colorString start:0 length:2]
                && [self parseColorComponent:&red from:colorString start:2 length:2]
                && [self parseColorComponent:&green from:colorString start:4 length:2]
                && [self parseColorComponent:&blue from:colorString start:6 length:2];
            break;
        default:
            valid = NO;
            break;
    }
    if (!valid) {
        RCTLogError(@"[Navigation] Invalid color value '%@'. Expected #RRGGBB or #AARRGGBB.", hexString);
        return nil;
    }
    return [UIColor colorWithRed:red green:green blue:blue alpha:alpha];
}

+ (BOOL)parseColorComponent:(CGFloat *)outComponent from:(NSString *)string start:(NSUInteger)start length:(NSUInteger)length {
    NSString *substring = [string substringWithRange:NSMakeRange(start, length)];
    NSString *fullHex = length == 2 ? substring : [NSString stringWithFormat:@"0%@", substring];
    unsigned hexComponent = 0;
    NSScanner *scanner = [NSScanner scannerWithString:fullHex];
    if (![scanner scanHexInt:&hexComponent] || !scanner.isAtEnd) {
        return NO;
    }
    if (outComponent) {
        *outComponent = hexComponent / 255.0f;
    }
    return YES;
}

+ (UIImage *)imageWithColor:(UIColor *)color {
    if (!color) {
        return [UIImage new];
    }
    CGRect rect = CGRectMake(0.0f, 0.0f, 1.0f, 1.0f);
    UIGraphicsImageRendererFormat *format = [UIGraphicsImageRendererFormat defaultFormat];
    format.scale = 1.0f;
    format.opaque = NO;
    UIGraphicsImageRenderer *renderer = [[UIGraphicsImageRenderer alloc] initWithSize:rect.size format:format];
    return [renderer imageWithActions:^(UIGraphicsImageRendererContext * _Nonnull rendererContext) {
        [color setFill];
        [rendererContext fillRect:rect];
    }];
}

+ (UIImage *)UIImage:(NSDictionary *)json {
    if (![json isKindOfClass:[NSDictionary class]]) {
        return nil;
    }
    return [RCTConvert UIImage:json];
}

@end
