// UGUI banner: put it on an empty RectTransform inside your Canvas (anchored, any height). It keeps height 0 until an image
// that fits a listed size exactly has loaded, opens only while it is outside the screen, and counts a view after half of it
// was on screen for the minimum time. The label row (Sponsored / From Gully Labs + Why + Hide + Report) is required: assign it.
// Never on store, purchase, sign-in or reward-claim screens: pass that screen name (or noAds) and nothing is asked for.
using UnityEngine;
using UnityEngine.UI;

namespace SwoopAds
{
    [RequireComponent(typeof(RectTransform))]
    public class SwoopBanner : MonoBehaviour
    {
        public string screen = "level-end";
        public bool noAds;
        public bool askOnEnable = true;
        [Tooltip("0 x 0 = the biggest listed size that fits")] public AdSize size;
        public RawImage image;
        public Text label;
        public Button why, hide, report;
        [Tooltip("Height of the label row, at least 44")] public float rowHeight = 48;

        RectTransform rt; AdCard card; AdSize chosen; bool open, wantOpen; Viewability view; readonly Vector3[] corners = new Vector3[4];

        void Awake()
        {
            rt = (RectTransform)transform;
            SetHeight(0);
            if (hide) hide.onClick.AddListener(() => { if (card != null) Swoop.Beacon(card.Hide, Contract.HideBody(card.Id)); Close(); });
            if (why) why.onClick.AddListener(() => { if (card != null) Debug.Log("[Swoop] Why this ad? " + card.Why); }); // show card.Why in your own dialog
            if (report) report.onClick.AddListener(() => { if (card != null) { Swoop.OpenExternal(Contract.ReportPage(card.Id)); Swoop.Beacon(card.Hide, Contract.HideBody(card.Id)); Close(); } });
        }

        void OnEnable() { if (askOnEnable) Load(); }

        public void Load()
        {
            if (label == null || hide == null || report == null) { Debug.LogWarning("[Swoop] SwoopBanner needs its label row (label, Hide, Report)"); return; }
            if (!Swoop.MayLoad(GetInstanceID().ToString())) return;
            var canvas = GetComponentInParent<Canvas>();
            float scale = canvas ? canvas.scaleFactor : 1;
            float avail = (rt.rect.width > 0 ? rt.rect.width : Screen.width / scale);
            var sizes = Rules.Sizes(avail, size.width > 0 ? size : (AdSize?)null);
            if (sizes.Count == 0) return;
            Swoop.LoadCard(screen, noAds, c =>
            {
                if (c == null) return;
                if (Swoop.TestMode) { Fill(c, Texture2D.grayTexture, sizes[0]); return; }
                if (c.ImageUrl == null) return;
                Swoop.Run(Swoop.Get(c.ImageUrl, r =>
                {
                    if (r.result != UnityEngine.Networking.UnityWebRequest.Result.Success) return;
                    var tex = UnityEngine.Networking.DownloadHandlerTexture.GetContent(r);
                    float px = scale;
                    foreach (var s in sizes) if (Rules.FitsExactly(tex.width, tex.height, s, px)) { Fill(c, tex, s); return; }
                }, texture: true));
            });
        }

        void Fill(AdCard c, Texture tex, AdSize s)
        {
            card = c; chosen = s; image.texture = tex; label.text = c.Promoted ? c.Label + " · Promoted" : c.Label;
            image.rectTransform.sizeDelta = new Vector2(s.width, s.height);
            view = new Viewability(c.MinVisibleMs); wantOpen = true;
        }

        void Close() { open = false; wantOpen = false; card = null; SetHeight(0); }
        void SetHeight(float h) { rt.SetSizeWithCurrentAnchors(RectTransform.Axis.Vertical, h); bool on = h > 0; if (image) image.enabled = on; if (label) label.transform.parent.gameObject.SetActive(on); }

        void Update()
        {
            if (card == null) return;
            rt.GetWorldCorners(corners);
            var cam = GetComponentInParent<Canvas>()?.renderMode == RenderMode.ScreenSpaceOverlay ? null : GetComponentInParent<Canvas>()?.worldCamera;
            Vector2 a = RectTransformUtility.WorldToScreenPoint(cam, corners[0]), b = RectTransformUtility.WorldToScreenPoint(cam, corners[2]);
            if (wantOpen && !open && b.y <= 0) { open = true; wantOpen = false; SetHeight(chosen.height + rowHeight); } // below the screen: nothing the player sees moves
            if (!open || view.Fired) return;
            float w = b.x - a.x, h = b.y - a.y;
            float vw = Mathf.Max(0, Mathf.Min(b.x, Screen.width) - Mathf.Max(a.x, 0)), vh = Mathf.Max(0, Mathf.Min(b.y, Screen.height) - Mathf.Max(a.y, 0));
            double f = w > 0 && h > 0 && label.isActiveAndEnabled ? (vw * vh) / (w * h) : 0;
            if (view.Sample(f, Application.isFocused, Swoop.NowMs)) Swoop.Beacon(card.Events, Contract.ImpressionBody(card.Id, card.MinVisibleMs));
        }

        /// Wire this to your banner's Button (or a click on the RawImage).
        public void OnClick() { if (card != null) Swoop.OpenExternal(card.Href); }
    }
}
