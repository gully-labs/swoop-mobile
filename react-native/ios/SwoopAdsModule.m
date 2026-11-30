// Exposes SwoopAdsModule.swift to React Native. NOT COMPILED here.
#import <React/RCTBridgeModule.h>
@interface RCT_EXTERN_MODULE(SwoopAds, NSObject)
RCT_EXTERN_METHOD(openOffers:(NSString *)siteKey)
RCT_EXTERN_METHOD(showRewarded:(NSString *)token offerId:(NSString *)offerId resolve:(RCTPromiseResolveBlock)resolve reject:(RCTPromiseRejectBlock)reject)
@end
