// EditMode tests (Window > General > Test Runner). NOT RUN here (no Unity).
using NUnit.Framework;
using SwoopAds;

public class RulesTests
{
    [Test] public void MoneyStoreAndSignInScreensGetNothing()
    {
        Assert.AreEqual("money_page", Rules.Refusal("shop", false));
        Assert.AreEqual("money_page", Rules.Refusal("claim-reward", false));
        Assert.AreEqual("sign_in_page", Rules.Refusal("login", false));
        Assert.AreEqual("no_ads_screen", Rules.Refusal("level-end", true));
        Assert.IsNull(Rules.Refusal("level-end", false));
    }
    [Test] public void ExactFit()
    {
        Assert.IsTrue(Rules.FitsExactly(640, 100, new AdSize(320, 50), 2));
        Assert.IsFalse(Rules.FitsExactly(640, 120, new AdSize(320, 50), 2));
    }
    [Test] public void ParsesAndRefusesForeignBeacons()
    {
        var ok = "{\"items\":[{\"kind\":\"ad\",\"id\":\"srv_abcdef12\",\"title\":\"Hi\",\"href\":\"https://offers.kre8.fun/v1/ads/click/srv_abcdef12\",\"beacons\":{\"events\":\"https://offers.kre8.fun/v1/ads/events\",\"hide\":\"https://offers.kre8.fun/v1/ads/hide\",\"report\":\"https://offers.kre8.fun/v1/ads/report\",\"minVisibleMs\":500},\"raw\":{\"house\":true}}]}";
        var c = Contract.Parse(ok, Contract.DefaultBase, out _);
        Assert.AreEqual("From Gully Labs", c.Label);
        Assert.AreEqual(1000, c.MinVisibleMs);
        Assert.IsNull(Contract.Parse(ok.Replace("https://offers.kre8.fun/v1/ads/events", "https://evil.example/x"), Contract.DefaultBase, out _));
    }
    [Test] public void ViewTiming()
    {
        var v = new Viewability(1000);
        Assert.IsFalse(v.Sample(0.6, true, 0));
        Assert.IsTrue(v.Sample(0.6, true, 1000));
        Assert.IsFalse(v.Sample(0.6, true, 2000));
    }
}
