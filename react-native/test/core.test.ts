import { describe, expect, it } from 'vitest'
import * as c from '../src/core'

const base = 'https://offers.kre8.fun'
const feed = (o: { house?: boolean; events?: string; href?: string } = {}) => ({
  placement: 'home_feed',
  reason: null,
  items: [{ kind: 'ad', id: 'srv_abcdef12', label: 'Sponsored', badge: null, title: 'Hello', body: 'World', cta: 'Open', imageUrl: 'https://cdn.example/a.png',
    href: o.href ?? `${base}/v1/ads/click/srv_abcdef12`, advertiser: 'Acme', why: 'It matches.',
    beacons: { events: o.events ?? `${base}/v1/ads/events`, hide: `${base}/v1/ads/hide`, report: `${base}/v1/ads/report`, minVisibleMs: 500 }, raw: { house: !!o.house } }],
})

describe('rules', () => {
  it('refuses money, sign-in and marked screens', () => {
    for (const s of ['checkout', 'wallet', 'swap', 'buy-coin', 'claim_reward']) expect(c.refusal(s)).toBe('money_page')
    for (const s of ['login', 'sign-in', 'settings', 'verify']) expect(c.refusal(s)).toBe('sign_in_page')
    expect(c.refusal('feed', true)).toBe('no_ads_screen')
    expect(c.refusal('Feed Screen!')).toBe('bad_screen')
    expect(c.refusal('feed')).toBeNull()
    expect(c.refusal('swapmeet')).toBeNull()
  })
  it('sizes and exact fit', () => {
    expect(c.sizesFor('banner', 360).map((s) => `${s.width}x${s.height}`)).toEqual(['320x100', '320x50', '300x250'])
    expect(c.sizesFor('banner', 290)).toEqual([])
    expect(c.fitsExactly(960, 150, { width: 320, height: 50 }, 3)).toBe(true)
    expect(c.fitsExactly(320, 50, { width: 320, height: 50 }, 3)).toBe(false)
    expect(c.fitsExactly(960, 200, { width: 320, height: 50 }, 3)).toBe(false)
  })
  it('keys', () => {
    expect(c.isSiteKey('pk_abc123xyz')).toBe(true)
    expect(c.looksSecret('sk_live_0123456789abcdef')).toBe(true)
  })
})

describe('contract', () => {
  it('feed url', () => {
    expect(c.feedUrl(base, 'pk_test123', 'home_feed', 'feed', { topic: 'music', other: 'x' })).toBe(`${base}/v1/ads/feed?placement=home_feed&page=feed&offers=0&n=1&spot=pk_test123&topic=music`)
  })
  it('parses, labels house cards, refuses foreign beacons and http links', () => {
    const r = c.parseFeed(feed(), base)
    expect(r.card?.id).toBe('srv_abcdef12')
    expect(r.card?.minVisibleMs).toBe(1000)
    expect(c.parseFeed(feed({ house: true }), base).card?.label).toBe('From Gully Labs')
    expect(c.parseFeed(feed({ events: 'https://evil.example/x' }), base).card).toBeNull()
    expect(c.parseFeed(feed({ href: 'http://acme.example/' }), base).card).toBeNull()
    expect(c.parseFeed({ items: [], reason: 'no_ads_page' }, base).reason).toBe('no_ads_page')
    expect(c.parseFeed(null, base).reason).toBe('bad_body')
  })
  it('bodies and user agent', () => {
    expect(c.impressionBody('srv_x', 1000)).toBe('{"serve":"srv_x","kind":"impression","visibleMs":1000}')
    expect(c.userAgent('android', '14', 'com.example.app')).not.toMatch(/bot|crawl|spider|headless|curl|wget|httpclient|okhttp\/[0-2]\./i)
  })
})

describe('view timing and caps', () => {
  it('half on screen for the minimum time, once, a break starts again', () => {
    const v = new c.Viewability(1000)
    expect(v.sample(0.6, true, 0)).toBe(false)
    expect(v.sample(0.4, true, 600)).toBe(false)
    expect(v.sample(0.6, true, 700)).toBe(false)
    expect(v.sample(0.6, true, 1700)).toBe(true)
    expect(v.sample(0.6, true, 3000)).toBe(false)
    expect(new c.Viewability(1000).sample(1, false, 5000)).toBe(false)
  })
  it('fraction on screen', () => {
    expect(c.fraction({ x: 0, y: 750, width: 100, height: 100 }, { width: 400, height: 800 })).toBeCloseTo(0.5)
    expect(c.fraction({ x: 0, y: 900, width: 100, height: 100 }, { width: 400, height: 800 })).toBe(0)
  })
  it('once a minute per view, a serve once', () => {
    const f = new c.FrequencyCap()
    expect(f.mayLoad('a', 0)).toBe(true)
    expect(f.mayLoad('a', 59_999)).toBe(false)
    expect(f.mayLoad('a', 60_000)).toBe(true)
    expect(f.firstTime('srv_1')).toBe(true)
    expect(f.firstTime('srv_1')).toBe(false)
  })
})

describe('phase 1 unit page', () => {
  it('unit url and wrapper', () => {
    expect(c.unitUrl(base, 'pk_test123', 'native', 360, undefined, 'feed', 'home_feed')).toBe(`${base}/widget/unit?id=app&aw=360&unit=native&theme=auto&slot=home_feed&page=feed&spot=pk_test123#loc=%2Ffeed`)
    const h = c.wrapper(`${base}/widget/unit?id=app`, 360)
    expect(h).toContain('e.origin!==O')
    expect(h).toContain('"https://offers.kre8.fun"')
    expect(h).toContain("default-src 'none'; frame-src https://offers.kre8.fun; script-src 'unsafe-inline'")
    expect(h).not.toMatch(/<script[^>]+src=/)
    expect(c.wrapperCsp('https://x" onload="y')).toContain("frame-src 'none'")
    expect(c.wrapperCsp('http://offers.kre8.fun')).toContain("frame-src 'none'")
    expect(c.wrapper('https://x/"><script>', 1)).not.toContain('"><script>')
  })
  it('messages are bounded', () => {
    expect(c.parseUnitMsg('{"type":"swoop:fit","w":99999,"h":250}')).toEqual({ type: 'swoop:fit', w: 1200, h: 250, state: null, reason: null })
    expect(c.parseUnitMsg('{"type":"x"}')).toBeNull()
    expect(c.parseUnitMsg('nope')).toBeNull()
  })
})
