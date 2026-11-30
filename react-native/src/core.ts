/**
 * Swoop Ads core for React Native: the serve contract (docs/mobile-serve.md), the rules and view timing. Pure TypeScript, no
 * React Native import, so it is unit-tested with vitest. Field names are the server's.
 */
export const VERSION = '0.1.0'
export const DEFAULT_BASE = 'https://offers.kre8.fun'

export type Size = { width: number; height: number }
export const BANNER_SIZES: Size[] = [[1200, 400], [970, 250], [728, 90], [600, 200], [468, 60], [320, 100], [320, 50], [300, 250]].map(([width, height]) => ({ width, height }))
export const NATIVE_SIZES: Size[] = [{ width: 480, height: 160 }, { width: 320, height: 140 }]

const words = (w: string) => new RegExp(`(^|[/#_.-])(${w})($|[/?_.-])`, 'i')
const MONEY = words('checkout|cart|pay|payment|payments|buy|sell|swap|trade|claim|claims|mint|bridge|withdraw|deposit|send|wallet|launch|lock|stake|confirm|approve')
const SIGN_IN = words('login|log-in|signin|sign-in|signup|sign-up|register|auth|oauth|password|reset|2fa|mfa|verify|connect|consent|recover|settings|onboard|welcome')
export const REPORT_REASONS: [string, string][] = [['misleading', 'Misleading'], ['scam', 'Looks like a scam'], ['offensive', 'Offensive'], ['sexual', 'Sexual'], ['illegal', 'Illegal'], ['wrong_label', 'Wrong label'], ['too_loud', 'Too loud'], ['other', 'Something else']]

export const isSiteKey = (s: string) => /^pk_[A-Za-z0-9_-]{6,80}$/.test(s)
export const looksSecret = (s: string) => /sk_[A-Za-z0-9_-]{10,}/.test(s)
export const screenSlug = (s: string) => {
  const t = s.trim().toLowerCase()
  return /^[a-z0-9][a-z0-9_-]{0,31}$/.test(t) ? t : null
}
export function refusal(screen: string, noAds = false): string | null {
  if (noAds) return 'no_ads_screen'
  const s = screenSlug(screen)
  if (!s) return 'bad_screen'
  if (MONEY.test(`/${s}`)) return 'money_page'
  if (SIGN_IN.test(`/${s}`)) return 'sign_in_page'
  return null
}
export const sizesFor = (kind: 'banner' | 'native', avail: number, want?: Size) =>
  (kind === 'banner' ? BANNER_SIZES : NATIVE_SIZES).filter((s) => (!want || (s.width === want.width && s.height === want.height)) && s.width <= avail)
export function fitsExactly(pxW: number, pxH: number, s: Size, scale = 1) {
  if (!(pxW > 0 && pxH > 0)) return false
  const want = s.width / s.height
  return pxW >= s.width * scale - 0.5 && Math.abs(pxW / pxH - want) <= 0.01 * want
}
export const label = (house: boolean) => (house ? 'From Gully Labs' : 'Sponsored')

export interface AdCard {
  id: string
  label: string
  promoted: boolean
  title: string
  body: string
  cta: string
  imageUrl: string | null
  href: string
  advertiser: string | null
  why: string
  events: string
  hide: string
  report: string
  minVisibleMs: number
  house: boolean
}

export function feedUrl(base: string, siteKey: string, slot: string, screen: string, extra: Record<string, string> = {}) {
  const q = new URLSearchParams({ placement: slot, page: screen, offers: '0', n: '1', spot: siteKey })
  for (const k of ['creator', 'content', 'topic']) if (extra[k]) q.set(k, extra[k].slice(0, 128))
  return `${base.replace(/\/$/, '')}/v1/ads/feed?${q.toString()}`
}

const hostOf = (u: string) => {
  const m = /^https:\/\/([^/?#:]+)/i.exec(u)
  return m ? m[1].toLowerCase() : null
}
export function safeUrl(u: unknown, base: string, sameHost: boolean): string | null {
  if (typeof u !== 'string') return null
  const h = hostOf(u)
  if (!h) return null
  if (sameHost && h !== hostOf(base)) return null
  return u
}

export function parseFeed(body: unknown, base: string): { card: AdCard | null; reason: string | null } {
  const o = body as { items?: unknown; reason?: unknown } | null
  if (!o || typeof o !== 'object') return { card: null, reason: 'bad_body' }
  const reason = typeof o.reason === 'string' ? o.reason : null
  for (const c of Array.isArray(o.items) ? (o.items as Record<string, any>[]) : []) {
    if (!c || c.kind !== 'ad' || typeof c.id !== 'string' || !/^srv_[A-Za-z0-9_-]{6,64}$/.test(c.id)) continue
    const b = c.beacons ?? {}
    const events = safeUrl(b.events, base, true), hide = safeUrl(b.hide, base, true), report = safeUrl(b.report, base, true), href = safeUrl(c.href, base, false)
    if (!events || !hide || !report || !href) continue
    const house = c.raw?.house === true
    const s = (k: string, n: number) => String(c[k] ?? '').slice(0, n)
    return {
      card: {
        id: c.id, label: label(house), promoted: c.badge === 'Promoted', title: s('title', 120), body: s('body', 300), cta: s('cta', 40),
        imageUrl: safeUrl(c.imageUrl, base, false), href, advertiser: typeof c.advertiser === 'string' && c.advertiser ? c.advertiser.slice(0, 80) : null,
        why: s('why', 300) || 'It matches this screen.', events, hide, report, minVisibleMs: Math.max(1000, Number(b.minVisibleMs) || 1000), house,
      },
      reason: null,
    }
  }
  return { card: null, reason: reason ?? 'no_fill' }
}

/** Half on screen for the minimum time without a break, app in front. Answers true once. */
export class Viewability {
  private since = -1
  fired = false
  constructor(private minMs: number) {}
  sample(fraction: number, foreground: boolean, now: number) {
    if (this.fired) return false
    if (!foreground || fraction < 0.5) {
      this.since = -1
      return false
    }
    if (this.since < 0) this.since = now
    if (now - this.since >= this.minMs) return (this.fired = true)
    return false
  }
}
/** Visible share of a box (all in screen coordinates). */
export function fraction(box: { x: number; y: number; width: number; height: number }, screen: { width: number; height: number }) {
  if (box.width <= 0 || box.height <= 0) return 0
  const w = Math.max(0, Math.min(box.x + box.width, screen.width) - Math.max(box.x, 0))
  const h = Math.max(0, Math.min(box.y + box.height, screen.height) - Math.max(box.y, 0))
  return (w * h) / (box.width * box.height)
}

export class FrequencyCap {
  private last = new Map<string, number>()
  private seen = new Set<string>()
  constructor(private minReloadMs = 60_000) {}
  mayLoad(key: string, now: number) {
    const t = this.last.get(key)
    if (t !== undefined && now - t < this.minReloadMs) return false
    this.last.set(key, now)
    return true
  }
  firstTime(serve: string) {
    if (this.seen.has(serve)) return false
    this.seen.add(serve)
    return true
  }
}

export const impressionBody = (serve: string, visibleMs: number) => JSON.stringify({ serve, kind: 'impression', visibleMs })
export const hideBody = (serve: string) => JSON.stringify({ serve })
export const reportBody = (serve: string, reason: string, details = '') => JSON.stringify({ serve, reason, details: details.slice(0, 1000) })
export const reportPage = (serve: string) => `https://swoopads.xyz/report/?serve=${encodeURIComponent(serve)}`
export const userAgent = (os: string, osVersion: string, appId: string) => `SwoopSDK/${VERSION} (ReactNative ${os} ${osVersion}; ${appId.replace(/[^A-Za-z0-9._]/g, '').slice(0, 80)})`

// ---- phase 1 renderer: the hosted unit page in a web view (react-native-webview), same design as the Android/iOS SDKs
export const WRAPPER_BASE = 'https://swoopads.xyz/'
export function unitUrl(base: string, siteKey: string, unit: string, avail: number, size: Size | undefined, screen: string, slot: string, theme = 'auto') {
  const q = new URLSearchParams({ id: 'app', aw: String(Math.floor(avail)), unit, theme, slot, page: screen, spot: siteKey })
  if (size) q.set('size', `${size.width}x${size.height}`)
  return `${base.replace(/\/$/, '')}/widget/unit?${q.toString()}#loc=${encodeURIComponent(`/${screen}`)}`
}
/** The wrapper's own policy: frame the unit page's origin, run its one inline script, nothing else (no remote script, so nothing to pin). */
export const wrapperCsp = (origin: string) =>
  `default-src 'none'; frame-src ${/^https:\/\/[A-Za-z0-9.-]+(:[0-9]{1,5})?$/.test(origin) ? origin : "'none'"}; script-src 'unsafe-inline'; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'`
export function wrapper(unit: string, width: number) {
  const origin = (/^https:\/\/[^/?#]+/i.exec(unit) ?? [''])[0]
  return `<!doctype html><html><head><meta charset="utf-8"><meta http-equiv="Content-Security-Policy" content="${wrapperCsp(origin)}"><meta name="viewport" content="width=device-width,initial-scale=1">
<style>html,body{margin:0;padding:0;background:transparent;overflow:hidden}iframe{border:0;display:block;width:${Math.floor(width)}px;height:0}</style></head><body>
<iframe id="u" title="Sponsored" referrerpolicy="no-referrer" sandbox="allow-scripts allow-same-origin allow-popups allow-popups-to-escape-sandbox" src="${unit.replace(/"/g, '%22')}"></iframe>
<script>(function(){var O=${JSON.stringify(origin)},f=document.getElementById('u');
function send(m){try{window.ReactNativeWebView.postMessage(JSON.stringify(m))}catch(e){}}
window.addEventListener('message',function(e){var m=e.data;if(e.origin!==O||e.source!==f.contentWindow||!m||typeof m.type!=='string'||m.type.indexOf('swoop:')!==0)return;
if(m.type==='swoop:fit'){f.style.height=Math.max(0,Math.min(Number(m.h)||0,600))+'px'}
send({type:m.type,w:Number(m.w)||0,h:Number(m.h)||0,state:m.state?String(m.state).slice(0,12):null,reason:m.reason?String(m.reason).slice(0,40):null})});
window.swoopVisible=function(v){try{f.contentWindow.postMessage({type:'swoop:visible',v:v===true},O)}catch(e){}};})();</script></body></html>`
}
export type UnitMsg = { type: string; w: number; h: number; state: string | null; reason: string | null }
export function parseUnitMsg(s: string): UnitMsg | null {
  try {
    const o = JSON.parse(s)
    if (!o || typeof o.type !== 'string' || !o.type.startsWith('swoop:')) return null
    const n = (v: unknown, hi: number) => Math.min(Math.max(Number(v) || 0, 0), hi)
    return { type: o.type, w: n(o.w, 1200), h: n(o.h, 600), state: typeof o.state === 'string' ? o.state : null, reason: typeof o.reason === 'string' ? o.reason : null }
  } catch {
    return null
  }
}
