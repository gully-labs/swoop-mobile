// Unity sample. NOT RUN (no Unity on the build machines). Add it to an empty GameObject in a scene with a Canvas.
// It starts Swoop in test mode and builds one banner with its label row inside the slot you assign (place the slot below the
// first screen of a scroll view), plus an "Earn rewards" button. Put your app Spot key in siteKey and untick testMode for real units.
using UnityEngine;
using UnityEngine.UI;

namespace SwoopAds.Samples
{
    public class SwoopSample : MonoBehaviour
    {
        public string siteKey = "pk_sample_test";
        public bool testMode = true;
        [Tooltip("An empty RectTransform inside your Canvas, placed below the first screen")] public RectTransform bannerSlot;
        [Tooltip("A button that says what it opens, for example: Earn rewards")] public Button offersButton;

        void Start()
        {
            Swoop.Init(siteKey, testMode: testMode);
            if (offersButton) offersButton.onClick.AddListener(Swoop.OpenOffers); // only from the player's own tap
            if (!bannerSlot) { Debug.LogWarning("[Swoop sample] assign bannerSlot"); return; }
            var font = Resources.GetBuiltinResource<Font>("LegacyRuntime.ttf");
            var banner = bannerSlot.gameObject.AddComponent<SwoopBanner>();
            banner.askOnEnable = false;           // AddComponent runs OnEnable before the fields below are set
            banner.screen = "level-end";          // never a store, purchase, sign-in or reward-claim screen
            banner.size = new AdSize(320, 50);
            banner.image = Child<RawImage>("Image");
            banner.label = Child<Text>("Label"); banner.label.font = font;
            banner.why = TextButton("Why", font); banner.hide = TextButton("Hide", font); banner.report = TextButton("Report", font);
            banner.Load();
        }

        T Child<T>(string name) where T : Component
        {
            var go = new GameObject(name, typeof(RectTransform));
            go.transform.SetParent(bannerSlot, false);
            return go.AddComponent<T>();
        }

        Button TextButton(string text, Font font)
        {
            var b = Child<Button>(text);
            var t = new GameObject("Text", typeof(RectTransform)).AddComponent<Text>();
            t.transform.SetParent(b.transform, false); t.text = text; t.font = font; t.color = Color.black;
            ((RectTransform)b.transform).sizeDelta = new Vector2(64, 44); // 44 px tap target
            return b;
        }
    }
}
