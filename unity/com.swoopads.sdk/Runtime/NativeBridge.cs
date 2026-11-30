// Offers screen + rewarded video through the native Swoop SDKs (Android AAR / iOS Swift package), the web on WebGL.
// UNTESTED (no Unity here). Android: add swoop-android-0.1.0.aar to Plugins/Android. iOS: add the SwoopAds Swift package to the
// exported Xcode project (Unity-iPhone target) and keep Plugins/iOS/SwoopUnityBridge.mm.
using System;
using System.Runtime.InteropServices;
using UnityEngine;

namespace SwoopAds
{
    static class NativeBridge
    {
        static Action<int, string> pending;

        class Receiver : MonoBehaviour
        {
            // "points|message" from the native side (UnitySendMessage)
            public void OnRewarded(string s)
            {
                var i = s.IndexOf('|');
                int.TryParse(i > 0 ? s.Substring(0, i) : "-1", out var p);
                var cb = pending; pending = null;
                cb?.Invoke(p, i > 0 ? s.Substring(i + 1) : s);
            }
        }
        static string ReceiverName()
        {
            const string n = "SwoopAdsReceiver";
            if (GameObject.Find(n) == null) { var go = new GameObject(n); UnityEngine.Object.DontDestroyOnLoad(go); go.AddComponent<Receiver>(); }
            return n;
        }

#if UNITY_IOS && !UNITY_EDITOR
        [DllImport("__Internal")] static extern void swoop_open_offers(string siteKey, string baseUrl);
        [DllImport("__Internal")] static extern void swoop_show_rewarded(string token, string offerId, int seconds, string receiver);
#endif
#if UNITY_WEBGL && !UNITY_EDITOR
        [DllImport("__Internal")] static extern void SwoopWebOpenOffers(string url);
#endif

        public static void OpenOffers(string siteKey, string baseUrl)
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            using (var player = new AndroidJavaClass("com.unity3d.player.UnityPlayer"))
            using (var bridge = new AndroidJavaClass("xyz.swoopads.sdk.SwoopBridge"))
                bridge.CallStatic("openOffers", player.GetStatic<AndroidJavaObject>("currentActivity"), siteKey, baseUrl);
#elif UNITY_IOS && !UNITY_EDITOR
            swoop_open_offers(siteKey, baseUrl);
#elif UNITY_WEBGL && !UNITY_EDITOR
            SwoopWebOpenOffers(baseUrl + "/widget/frame?placement=" + UnityEngine.Networking.UnityWebRequest.EscapeURL(siteKey) + "&platform=webgl");
#else
            Application.OpenURL(baseUrl + "/widget/frame?placement=" + UnityEngine.Networking.UnityWebRequest.EscapeURL(siteKey) + "&platform=unity");
#endif
        }

        public static void ShowRewarded(string token, string offerId, int seconds, Action<int, string> done)
        {
            pending = done;
#if UNITY_ANDROID && !UNITY_EDITOR
            using (var player = new AndroidJavaClass("com.unity3d.player.UnityPlayer"))
            using (var bridge = new AndroidJavaClass("xyz.swoopads.sdk.SwoopBridge"))
                bridge.CallStatic("showRewarded", player.GetStatic<AndroidJavaObject>("currentActivity"), token, offerId, seconds, ReceiverName(), "OnRewarded");
#elif UNITY_IOS && !UNITY_EDITOR
            swoop_show_rewarded(token, offerId, seconds, ReceiverName());
#else
            pending = null;
            done?.Invoke(-1, "Rewarded video needs the native Swoop SDK (Android or iOS build).");
#endif
        }
    }
}
