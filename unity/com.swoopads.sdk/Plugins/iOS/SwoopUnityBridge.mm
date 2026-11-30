// iOS bridge for Unity: calls the @objc class SwoopUnity from the SwoopAds Swift package. UNTESTED (no Mac).
#import <Foundation/Foundation.h>
#import <SwoopAds/SwoopAds-Swift.h>

extern void UnitySendMessage(const char *obj, const char *method, const char *msg);

extern "C" {
void swoop_open_offers(const char *siteKey, const char *baseUrl) {
    [SwoopUnity openOffersWithSiteKey:[NSString stringWithUTF8String:siteKey] baseUrl:[NSString stringWithUTF8String:baseUrl]];
}
void swoop_show_rewarded(const char *token, const char *offerId, int seconds, const char *receiver) {
    NSString *recv = [NSString stringWithUTF8String:receiver];
    [SwoopUnity showRewardedWithToken:[NSString stringWithUTF8String:token] offerId:[NSString stringWithUTF8String:offerId] seconds:seconds done:^(NSInteger points, NSString *message) {
        NSString *s = [NSString stringWithFormat:@"%ld|%@", (long)points, message];
        UnitySendMessage(recv.UTF8String, "OnRewarded", s.UTF8String);
    }];
}
}
