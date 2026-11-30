package xyz.swoopads.sdk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {
    @Test fun moneyAndSignInScreensGetNothing() {
        for (s in listOf("checkout", "wallet", "swap", "buy-coin", "claim_reward", "send")) assertEquals(s, "money_page", Rules.refusal(s, false))
        for (s in listOf("login", "sign-in", "settings", "onboard", "verify")) assertEquals(s, "sign_in_page", Rules.refusal(s, false))
        assertEquals("no_ads_screen", Rules.refusal("feed", true))
        assertEquals("bad_screen", Rules.refusal("Feed Screen!", false))
        assertNull(Rules.refusal("feed", false))
        assertNull(Rules.refusal("level-3", false))
        assertNull(Rules.refusal("swapmeet", false)) // whole words only
    }

    @Test fun sizesFitTheWidth() {
        assertEquals(listOf(AdSize(320, 100), AdSize(320, 50), AdSize(300, 250)), Rules.sizesFor(UnitKind.BANNER, 360))
        assertEquals(listOf(AdSize(320, 50)), Rules.sizesFor(UnitKind.BANNER, 400, AdSize(320, 50)))
        assertTrue(Rules.sizesFor(UnitKind.BANNER, 290).isEmpty())
        assertEquals(listOf(AdSize(320, 140)), Rules.sizesFor(UnitKind.NATIVE, 400))
    }

    @Test fun exactFitOnly() {
        val s = AdSize(320, 50)
        assertTrue(Rules.fitsExactly(640, 100, s, 2f))
        assertTrue(Rules.fitsExactly(960, 150, s, 2f))
        assertFalse(Rules.fitsExactly(320, 50, s, 2f)) // too few pixels on a 2x screen
        assertFalse(Rules.fitsExactly(640, 120, s, 2f)) // wrong shape
        assertFalse(Rules.fitsExactly(0, 0, s, 1f))
    }

    @Test fun keys() {
        assertTrue(Rules.isSiteKey("pk_abc123xyz"))
        assertFalse(Rules.isSiteKey("sk_abc123xyz"))
        assertTrue(Rules.looksSecret("sk_live_0123456789abcdef"))
        assertEquals("From Gully Labs", Rules.label(true))
        assertEquals("Sponsored", Rules.label(false))
    }
}

class ContractTest {
    private val base = "https://offers.kre8.fun"
    private fun feed(extra: String = "", house: Boolean = false, href: String = "$base/v1/ads/click/srv_abcdef12") = """
        {"placement":"home_feed","reason":null,"items":[{"kind":"ad","id":"srv_abcdef12","label":"Sponsored","badge":null,"title":"Hello",
        "body":"World","cta":"Open","imageUrl":"https://cdn.example/a.png","href":"$href","advertiser":"Acme","whyLabel":"Why this ad?",
        "why":"It matches this page.","beacons":{"events":"$base/v1/ads/events","hide":"$base/v1/ads/hide","report":"$base/v1/ads/report","minVisibleMs":500},
        "raw":{"house":$house}$extra}]}
    """.trimIndent()

    @Test fun feedUrlHasTheContractFields() {
        val u = Contract.feedUrl(base, "pk_test123", "home_feed", "feed", mapOf("topic" to "music", "other" to "x"))
        assertEquals("$base/v1/ads/feed?placement=home_feed&page=feed&offers=0&n=1&spot=pk_test123&topic=music", u)
    }

    @Test fun parsesACard() {
        val c = Contract.parseFeed(feed(), base).card
        assertNotNull(c)
        c!!
        assertEquals("srv_abcdef12", c.id)
        assertEquals("Sponsored", c.label)
        assertEquals(1000L, c.minVisibleMs) // never under 1 s
        assertEquals("$base/v1/ads/events", c.events)
    }

    @Test fun houseCardsSayFromGullyLabs() {
        assertEquals("From Gully Labs", Contract.parseFeed(feed(house = true), base).card!!.label)
    }

    @Test fun refusesForeignBeaconsAndHttpLinks() {
        val evil = feed().replace("$base/v1/ads/events", "https://evil.example/collect")
        assertNull(Contract.parseFeed(evil, base).card)
        assertNull(Contract.parseFeed(feed(href = "http://acme.example/"), base).card)
    }

    @Test fun emptyAndBrokenBodies() {
        assertEquals("no_ads_page", Contract.parseFeed("""{"placement":"home_feed","items":[],"reason":"no_ads_page"}""", base).reason)
        assertEquals("bad_body", Contract.parseFeed("<html>", base).reason)
        assertEquals("no_fill", Contract.parseFeed("{}", base).reason)
        assertNull(Contract.parseFeed("""{"items":[{"kind":"offer","id":"off_1"}]}""", base).card)
    }

    @Test fun beaconBodies() {
        val o = org.json.JSONObject(Contract.impressionBody("srv_x", 1000)) // key order differs between JVM and Android org.json
        assertEquals("srv_x", o.getString("serve")); assertEquals("impression", o.getString("kind")); assertEquals(1000, o.getInt("visibleMs"))
        assertTrue(Contract.reportBody("srv_x", "scam").contains("\"reason\":\"scam\""))
    }

    @Test fun userAgentPassesTheBotFilter() {
        val ua = Contract.userAgent("0.1.0", "14", "com.example.app")
        val bot = Regex("bot|crawl|spider|slurp|headless|phantom|puppeteer|playwright|selenium|lighthouse|preview|facebookexternalhit|curl|wget|python-requests|httpclient|okhttp/[0-2]\\.", RegexOption.IGNORE_CASE)
        assertFalse(bot.containsMatchIn(ua))
        assertTrue(ua.length >= 8)
    }
}

class ViewabilityTest {
    @Test fun halfOnScreenForTheMinimumTime() {
        val v = Viewability(1000)
        assertFalse(v.sample(0.6, true, 0))
        assertFalse(v.sample(0.6, true, 999))
        assertTrue(v.sample(0.6, true, 1000))
        assertFalse(v.sample(0.6, true, 2000)) // once
    }

    @Test fun aBreakStartsAgain() {
        val v = Viewability(1000)
        v.sample(0.9, true, 0)
        v.sample(0.4, true, 500) // under half
        assertFalse(v.sample(0.9, true, 1200))
        assertTrue(v.sample(0.9, true, 2200))
        val bg = Viewability(1000)
        bg.sample(1.0, true, 0)
        bg.sample(1.0, false, 600) // app in the background
        assertFalse(bg.sample(1.0, true, 1100))
    }

    @Test fun fraction() {
        assertEquals(0.5, Viewability.fraction(100, 100, 100, 50), 1e-9)
        assertEquals(0.0, Viewability.fraction(0, 100, 100, 50), 1e-9)
    }
}

class FrequencyTest {
    @Test fun oncePerMinutePerView() {
        val f = FrequencyCap(60_000)
        assertTrue(f.mayLoad("a", 0))
        assertFalse(f.mayLoad("a", 59_999))
        assertTrue(f.mayLoad("b", 1))
        assertTrue(f.mayLoad("a", 60_000))
    }

    @Test fun aServeShowsOnce() {
        val f = FrequencyCap()
        assertTrue(f.firstTime("srv_1"))
        assertFalse(f.firstTime("srv_1"))
    }

    @Test fun crowdedOnPhones() {
        val screen = 2000
        assertTrue(FrequencyCap.crowded(2500, 300, listOf(intArrayOf(1000, 1300)), screen)) // 1200 px apart < a screen
        assertFalse(FrequencyCap.crowded(3400, 300, listOf(intArrayOf(1000, 1300)), screen))
        assertFalse(FrequencyCap.crowded(3400, 300, emptyList(), screen))
    }
}

class VastTest {
    @Test fun firstMp4() {
        val xml = """<VAST version="4.2"><Ad><InLine><Creatives><Creative><Linear><MediaFiles>
            <MediaFile delivery="progressive" type="video/webm" width="1280" height="720"><![CDATA[https://cdn.example/a.webm]]></MediaFile>
            <MediaFile delivery="progressive" type="video/mp4" width="1280" height="720"><![CDATA[ https://cdn.example/a.mp4 ]]></MediaFile>
            </MediaFiles></Linear></Creative></Creatives></InLine></Ad></VAST>"""
        assertEquals("https://cdn.example/a.mp4", Vast.mediaUrl(xml))
        assertNull(Vast.mediaUrl("""<VAST version="4.2"/>"""))
        assertNull(Vast.mediaUrl("""<MediaFile type="video/mp4">http://cdn.example/a.mp4</MediaFile>""")) // https only
    }

    @Test fun rewardedParsing() {
        val offers = RewardedContract.parseOffers("""{"offers":[{"id":"rwo_0123456789ab","sponsor":{"name":"Acme"},"seconds":15,"points":20},{"id":"bad"}],"capLeftToday":3}""")
        assertEquals(listOf(RewardedOffer("rwo_0123456789ab", "Acme", 15, 20)), offers)
        assertEquals("rws_abcdefgh12" to "https://offers.kre8.fun/v1/rewarded/serve/rws_abcdefgh12/vast",
            RewardedContract.parseStart("""{"serve":"rws_abcdefgh12","vastUrl":"https://offers.kre8.fun/v1/rewarded/serve/rws_abcdefgh12/vast"}""", "https://offers.kre8.fun"))
        assertNull(RewardedContract.parseStart("""{"serve":"rws_abcdefgh12","vastUrl":"https://evil.example/v"}""", "https://offers.kre8.fun"))
    }
}

class UnitPageTest {
    @Test fun unitUrlCarriesTheTagParameters() {
        val u = UnitPage.unitUrl("https://offers.kre8.fun", "pk_test123", "native", 360, null, "feed", "home_feed")
        assertEquals("https://offers.kre8.fun/widget/unit?id=app&aw=360&unit=native&theme=auto&slot=home_feed&page=feed&spot=pk_test123#loc=%2Ffeed", u)
        assertTrue(UnitPage.unitUrl("https://offers.kre8.fun", "pk_test123", "banner", 360, AdSize(320, 50), "feed", "home_feed").contains("&size=320x50#"))
    }

    @Test fun wrapperListensOnlyToTheUnitOrigin() {
        val h = UnitPage.wrapper("https://offers.kre8.fun/widget/unit?id=app", "https://offers.kre8.fun", 360)
        assertTrue(h.contains("e.origin!==O"))
        assertTrue(h.contains("\"https://offers.kre8.fun\""))
        assertTrue(h.contains("swoop:visible"))
        // the wrapper frames the unit origin only and loads no remote script
        assertTrue(h.contains("default-src 'none'; frame-src https://offers.kre8.fun; script-src 'unsafe-inline'"))
        assertFalse(Regex("<script[^>]+src=").containsMatchIn(h))
        assertTrue(UnitPage.csp("https://x\" onload=\"y").contains("frame-src 'none'"))
        assertTrue(UnitPage.csp("http://offers.kre8.fun").contains("frame-src 'none'"))
        assertFalse(UnitPage.wrapper("https://x/\"><script>", "https://x", 1).contains("\"><script>"))
    }

    @Test fun messagesAreBounded() {
        val m = UnitPage.parse("""{"type":"swoop:fit","w":99999,"h":250}""")!!
        assertEquals(1200, m.w); assertEquals(250, m.h)
        assertNull(UnitPage.parse("""{"type":"other"}"""))
        assertNull(UnitPage.parse("nope"))
        assertEquals("empty", UnitPage.parse("""{"type":"swoop:state","state":"empty","reason":"no_fill"}""")!!.state)
    }
}
