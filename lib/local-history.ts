export interface LoginEvent {
  id: string
  at: string
  device: string
  browser: string
  mode: 'persistent' | 'session'
}

const LOGIN_HISTORY_KEY = 'nova.login_history'

const detectDevice = () => {
  if (typeof navigator === 'undefined') return { device: 'Thiết bị không xác định', browser: 'Trình duyệt' }
  const ua = navigator.userAgent
  const device = /iPhone|iPad|iPod/i.test(ua)
    ? 'iPhone / iPad'
    : /Android/i.test(ua)
      ? 'Android'
      : /Macintosh|Mac OS X/i.test(ua)
        ? 'macOS'
        : /Windows/i.test(ua)
          ? 'Windows'
          : /Linux/i.test(ua)
            ? 'Linux'
            : 'Thiết bị không xác định'
  const browser = /Edg\//i.test(ua)
    ? 'Microsoft Edge'
    : /Chrome\//i.test(ua)
      ? 'Google Chrome'
      : /Firefox\//i.test(ua)
        ? 'Mozilla Firefox'
        : /Safari\//i.test(ua)
          ? 'Safari'
          : 'Trình duyệt'
  return { device, browser }
}

export function getLoginHistory(): LoginEvent[] {
  if (typeof window === 'undefined') return []
  try {
    const raw = window.localStorage.getItem(LOGIN_HISTORY_KEY)
    if (!raw) return []
    const parsed = JSON.parse(raw)
    return Array.isArray(parsed) ? (parsed as LoginEvent[]) : []
  } catch {
    return []
  }
}

export function recordLogin(mode: 'persistent' | 'session'): void {
  if (typeof window === 'undefined') return
  const { device, browser } = detectDevice()
  const event: LoginEvent = {
    id: `${Date.now()}-${Math.random().toString(16).slice(2)}`,
    at: new Date().toISOString(),
    device,
    browser,
    mode,
  }
  try {
    const next = [event, ...getLoginHistory()].slice(0, 20)
    window.localStorage.setItem(LOGIN_HISTORY_KEY, JSON.stringify(next))
  } catch {
    // Storage can be unavailable in private windows; the screen shows its empty state.
  }
}

export function clearLoginHistory(): void {
  if (typeof window === 'undefined') return
  window.localStorage.removeItem(LOGIN_HISTORY_KEY)
}
