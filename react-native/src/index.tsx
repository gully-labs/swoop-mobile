/**
 * @swoopads/react-native. NOT RUN in a React Native app here (no device or simulator on the build machines): the core it uses
 * (./core) is unit-tested; this file is written against the public React Native API only.
 *
 *   import { Swoop, SwoopBanner } from '@swoopads/react-native'
 *   Swoop.init({ siteKey: 'pk_…' })
 *   <SwoopBanner screen="feed" size={{ width: 320, height: 50 }} />
 *
 * The units are pure JS (Image + Text), so they work in Expo Go. When the app links the native SDK (NativeModules.SwoopAds,
 * from the Android/iOS packages in this repository), the offers screen and rewarded video use it; otherwise the offers screen
 * opens in the system browser and rewarded video says it needs the native SDK.
 */
import React, { useEffect, useRef, useState } from 'react'
import { Alert, AppState, Image, Linking, NativeModules, Platform, Pressable, Text, View, useWindowDimensions } from 'react-native'
import * as core from './core'

export * from './core'

/** The mounted View (has measureInWindow). Written this way so it is right with both the older and the 0.80+ React Native types. */
type ViewRef = React.ElementRef<typeof View>

type Options = { siteKey: string; baseUrl?: string; slot?: string; testMode?: boolean; appId?: string; render?: 'web' | 'native' }
// Phase 1: the hosted unit page through react-native-webview when the app has it (optional peer); else the pure-JS units.
let WebView: any = null
try { WebView = require('react-native-webview').WebView } catch { /* not installed: pure-JS units */ }
const cfg = { siteKey: '', baseUrl: core.DEFAULT_BASE, slot: 'home_feed', testMode: false, ua: '', render: 'web' as 'web' | 'native' }
const cap = new core.FrequencyCap()
const native: { openOffers?: (k: string) => void; showRewarded?: (token: string, offerId: string) => Promise<{ points: number | null; message: string }> } | undefined = NativeModules.SwoopAds

export const Swoop = {
  init(o: Options) {
    if (core.looksSecret(o.siteKey)) throw new Error('Swoop: that is a secret key (sk_…). Apps ship only the public site key (pk_…).')
    if (!core.isSiteKey(o.siteKey) && !o.testMode) throw new Error('Swoop: the site key must look like pk_…')
    Object.assign(cfg, { siteKey: o.siteKey, baseUrl: o.baseUrl ?? core.DEFAULT_BASE, slot: o.slot ?? 'home_feed', testMode: !!o.testMode, render: o.render ?? (WebView ? 'web' : 'native') })
    cfg.ua = core.userAgent(Platform.OS, String(Platform.Version), o.appId ?? 'rn-app')
  },
  /** Only from the viewer's own tap on a button that says what it opens. */
  openOffers() {
    if (native?.openOffers) return native.openOffers(cfg.siteKey)
    const os = Platform.OS === 'ios' ? 'ios' : 'android'
    Linking.openURL(`${cfg.baseUrl}/widget/frame?placement=${encodeURIComponent(cfg.siteKey)}&platform=${os}`)
  },
  /** Rewarded video needs the native SDK (full-screen player with exact on-screen timing). */
  async showRewarded(gullyIdToken: string, offerId: string) {
    if (!native?.showRewarded) return { points: null, message: 'Rewarded video needs the native Swoop SDK in this app.' }
    return native.showRewarded(gullyIdToken, offerId)
  },
}

const headers = () => ({ 'User-Agent': cfg.ua, accept: 'application/json' })
function beacon(url: string, body: string) {
  if (cfg.testMode) return console.log('[Swoop] test beacon', url)
  fetch(url, { method: 'POST', headers: { ...headers(), 'content-type': 'application/json' }, body, credentials: 'omit' }).catch(() => {})
}
async function loadCard(screen: string, noAds: boolean, extra: Record<string, string> = {}): Promise<core.AdCard | null> {
  if (!cfg.siteKey || core.refusal(screen, noAds)) return null
  if (cfg.testMode) {
    return { id: `srv_test_${Date.now()}`, label: 'Sponsored', promoted: false, title: 'Test ad', body: 'Swoop test mode: this is not a real ad.', cta: 'Open', imageUrl: null,
      href: 'https://swoopads.xyz/', advertiser: 'Swoop', why: 'Test mode.', events: `${core.DEFAULT_BASE}/v1/ads/events`, hide: `${core.DEFAULT_BASE}/v1/ads/hide`,
      report: `${core.DEFAULT_BASE}/v1/ads/report`, minVisibleMs: 1000, house: false }
  }
  try {
    const r = await fetch(core.feedUrl(cfg.baseUrl, cfg.siteKey, cfg.slot, core.screenSlug(screen)!, extra), { headers: headers(), credentials: 'omit' })
    if (r.status !== 200) return null
    const { card } = core.parseFeed(await r.json(), cfg.baseUrl)
    return card && cap.firstTime(card.id) ? card : null
  } catch {
    return null
  }
}

/** Label + Why + Hide + Report, 44 pt targets. Required inside every native ad. */
export function SwoopChoices({ card, onHidden }: { card: core.AdCard; onHidden: () => void }) {
  const btn = (t: string, f: () => void) => (
    <Pressable key={t} onPress={f} accessibilityRole="button" style={{ minHeight: 44, justifyContent: 'center', paddingHorizontal: 8 }}>
      <Text style={{ fontSize: 12 }}>{t}</Text>
    </Pressable>
  )
  return (
    <View style={{ flexDirection: 'row', alignItems: 'center' }}>
      <Text style={{ flex: 1, fontSize: 12, fontWeight: '700' }}>{card.promoted ? `${card.label} · Promoted` : card.label}</Text>
      {btn('Why this ad?', () => Alert.alert('Why this ad?', card.why))}
      {btn('Hide', () => { beacon(card.hide, core.hideBody(card.id)); onHidden() })}
      {btn('Report', () =>
        Alert.alert('Why are you reporting this ad?', undefined, [
          ...core.REPORT_REASONS.slice(0, 7).map(([code, text]) => ({ text, onPress: () => { beacon(card.report, core.reportBody(card.id, code)); onHidden() } })),
          { text: 'More to say…', onPress: () => Linking.openURL(core.reportPage(card.id)) },
          { text: 'Cancel', style: 'cancel' as const },
        ]),
      )}
    </View>
  )
}

/** Times a view: half on screen for the minimum time, app in front. */
function useViewTimer(card: core.AdCard | null, ref: React.RefObject<ViewRef | null>, active: boolean) {
  const screen = useWindowDimensions()
  useEffect(() => {
    if (!card || !active) return
    const v = new core.Viewability(card.minVisibleMs)
    const t = setInterval(() => {
      ref.current?.measureInWindow((x, y, width, height) => {
        if (v.sample(core.fraction({ x, y, width, height }, screen), AppState.currentState === 'active', Date.now())) {
          beacon(card.events, core.impressionBody(card.id, card.minVisibleMs))
          clearInterval(t)
        }
      })
    }, 250)
    return () => clearInterval(t)
  }, [card, active, screen.width, screen.height])
}

/**
 * One banner at a listed size: height 0 until an image that fits exactly has loaded, opens only while below the screen.
 */
export function SwoopBanner(p: { screen: string; size?: core.Size; noAds?: boolean; unit?: 'banner' | 'native' | 'text' }) {
  if (cfg.render === 'web' && WebView && !cfg.testMode) return <SwoopUnitWeb {...p} />
  return <SwoopBannerNative {...p} />
}

/**
 * Phase 1: the hosted unit page (it draws the card, label, Why/Hide/Report). Same rules kept here: no-ads screens, height 0 until
 * it fits, opens only below the screen, the page is told it is in view only while half of it is on screen with the app in front.
 */
function SwoopUnitWeb({ screen, size, noAds = false, unit = 'banner' }: { screen: string; size?: core.Size; noAds?: boolean; unit?: string }) {
  const win = useWindowDimensions()
  const ref = useRef<ViewRef>(null)
  const web = useRef<any>(null)
  const [fit, setFit] = useState<core.Size | null>(null)
  const [open, setOpen] = useState(false)
  const [viewed, setViewed] = useState(false)
  const key = useRef(`w${Math.random()}`).current
  const [go] = useState(() => !core.refusal(screen, noAds) && !!cfg.siteKey && cap.mayLoad(key, Date.now()))
  useEffect(() => {
    if (!fit || open) return
    const t = setInterval(() => ref.current?.measureInWindow((_x, y) => { if (y >= win.height) { setOpen(true); clearInterval(t) } }), 250)
    return () => clearInterval(t)
  }, [fit, open, win.height])
  useEffect(() => {
    if (!open || viewed) return
    let last = false
    const t = setInterval(() => ref.current?.measureInWindow((x, y, width, height) => {
      const on = core.fraction({ x, y, width, height }, win) >= 0.5 && AppState.currentState === 'active'
      if (on !== last) { last = on; web.current?.injectJavaScript(`window.swoopVisible&&window.swoopVisible(${on});true;`) }
    }), 250)
    return () => clearInterval(t)
  }, [open, viewed, win.width, win.height])
  if (!go) return null
  const html = core.wrapper(core.unitUrl(cfg.baseUrl, cfg.siteKey, unit, win.width, size, core.screenSlug(screen)!, cfg.slot), win.width)
  return (
    <View ref={ref} collapsable={false} style={{ height: open && fit ? fit.height : 0, overflow: 'hidden' }}>
      <WebView ref={web} source={{ html, baseUrl: core.WRAPPER_BASE }} originWhitelist={['https://*']} style={{ height: fit ? fit.height : 1, backgroundColor: 'transparent' }}
        scrollEnabled={false} javaScriptEnabled domStorageEnabled={false} incognito thirdPartyCookiesEnabled={false} allowFileAccess={false}
        mediaPlaybackRequiresUserAction setSupportMultipleWindows={false} mixedContentMode="never"
        onShouldStartLoadWithRequest={(r: { url: string; isTopFrame?: boolean; navigationType?: string }) => {
          if (r.navigationType !== 'click' && (r.url.startsWith(core.WRAPPER_BASE) || r.isTopFrame === false)) return true
          if (r.url.startsWith('https://')) Linking.openURL(r.url)
          return false
        }}
        onMessage={(e: { nativeEvent: { data: string } }) => {
          const m = core.parseUnitMsg(e.nativeEvent.data)
          if (!m) return
          if (m.type === 'swoop:fit' && m.w > 0 && m.h > 0) setFit({ width: m.w, height: m.h })
          if (m.type === 'swoop:state' && m.state === 'viewed') setViewed(true)
          if (m.type === 'swoop:state' && m.state === 'empty') { setFit(null); setOpen(false) }
        }} />
    </View>
  )
}

function SwoopBannerNative({ screen, size, noAds = false }: { screen: string; size?: core.Size; noAds?: boolean }) {
  const win = useWindowDimensions()
  const ref = useRef<ViewRef>(null)
  const [card, setCard] = useState<core.AdCard | null>(null)
  const [fit, setFit] = useState<core.Size | null>(null)
  const [open, setOpen] = useState(false)
  const key = useRef(`b${Math.random()}`).current
  useEffect(() => {
    let live = true
    const sizes = core.sizesFor('banner', win.width, size)
    if (!sizes.length || !cap.mayLoad(key, Date.now())) return
    loadCard(screen, noAds).then((c) => {
      if (!live || !c) return
      if (cfg.testMode || !c.imageUrl) { if (cfg.testMode) { setCard(c); setFit(sizes[0]) } return }
      Image.getSize(c.imageUrl, (w, h) => {
        const f = sizes.find((s) => core.fitsExactly(w, h, s, win.scale))
        if (live && f) { setCard(c); setFit(f) }
      }, () => {})
    })
    return () => { live = false }
  }, [screen, noAds])
  // open only while below the screen (nothing the viewer sees moves)
  useEffect(() => {
    if (!card || open) return
    const t = setInterval(() => ref.current?.measureInWindow((_x, y) => { if (y >= win.height) { setOpen(true); clearInterval(t) } }), 250)
    return () => clearInterval(t)
  }, [card, open, win.height])
  useViewTimer(card, ref, open)
  const hide = () => { setCard(null); setOpen(false) }
  return (
    <View ref={ref} collapsable={false} style={{ height: open && fit ? fit.height + 44 : 0, overflow: 'hidden' }}>
      {open && card && fit ? (
        <>
          <Pressable onPress={() => (cfg.testMode ? console.log('[Swoop] test open') : Linking.openURL(card.href))} accessibilityRole="link" accessibilityLabel={[card.advertiser, card.title, card.cta].filter(Boolean).join('. ')}>
            {card.imageUrl ? <Image source={{ uri: card.imageUrl }} style={{ width: fit.width, height: fit.height }} /> : (
              <View style={{ width: fit.width, height: fit.height, backgroundColor: '#E8E8EC', justifyContent: 'center', paddingLeft: 12 }}><Text>Test ad · Swoop · {fit.width}x{fit.height}</Text></View>
            )}
          </Pressable>
          <SwoopChoices card={card} onHidden={hide} />
        </>
      ) : null}
    </View>
  )
}

/** Native ad data for your own layout. Render <SwoopChoices> inside it and pass the root ref to `track`. */
export function useSwoopNativeAd(screen: string, noAds = false) {
  const [card, setCard] = useState<core.AdCard | null>(null)
  const ref = useRef<ViewRef>(null)
  useEffect(() => { loadCard(screen, noAds).then(setCard) }, [screen, noAds])
  useViewTimer(card, ref, !!card)
  return { ad: card, track: ref, open: () => card && !cfg.testMode && Linking.openURL(card.href), hidden: () => setCard(null) }
}
