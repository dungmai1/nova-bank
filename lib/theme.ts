/**
 * Theme choice and the class on <html>.
 *
 * Three choices, never a cycling button: Sáng · Tối · Hệ thống. `system` is the
 * default, so a first visit follows the operating system instead of forcing light.
 *
 * The choice is stored under `THEME_KEY` and applied as `.dark` on <html>, which is
 * where app/tokens.css re-declares every colour role. `COLOR_SCHEME` sits next to the
 * class in that file, so the browser paints its own controls (scrollbars, date pickers,
 * autofill) in the same theme.
 *
 * `THEME_SCRIPT` runs in <head> before the first paint: without it a dark-mode visitor
 * gets one white frame on every navigation.
 */

export type ThemeChoice = 'light' | 'dark' | 'system'
export type ResolvedTheme = 'light' | 'dark'

export const THEME_KEY = 'nova.theme'
export const THEME_OPTIONS: ReadonlyArray<{ value: ThemeChoice; label: string }> = [
  { value: 'light', label: 'Sáng' },
  { value: 'dark', label: 'Tối' },
  { value: 'system', label: 'Theo hệ thống' },
]

const darkQuery = () => window.matchMedia('(prefers-color-scheme: dark)')

export function isThemeChoice(value: unknown): value is ThemeChoice {
  return value === 'light' || value === 'dark' || value === 'system'
}

export function readThemeChoice(): ThemeChoice {
  try {
    const stored = window.localStorage.getItem(THEME_KEY)
    if (isThemeChoice(stored)) return stored
  } catch {
    // Private mode or blocked storage: fall back to the system.
  }
  return 'system'
}

export function resolveTheme(choice: ThemeChoice): ResolvedTheme {
  if (choice === 'system') return darkQuery().matches ? 'dark' : 'light'
  return choice
}

export function applyTheme(resolved: ResolvedTheme) {
  document.documentElement.classList.toggle('dark', resolved === 'dark')
}

export function storeThemeChoice(choice: ThemeChoice) {
  try {
    window.localStorage.setItem(THEME_KEY, choice)
  } catch {
    // A blocked storage only costs the preference, not the current screen.
  }
}

/**
 * Flip the class with transitions off for one frame: otherwise the page background
 * snaps while buttons and cards fade for 220ms, and the two look out of step.
 * app/base.css turns `.theme-flip *` transitions off.
 */
export function flipTheme(apply: () => void) {
  const root = document.documentElement
  root.classList.add('theme-flip')
  apply()
  window.requestAnimationFrame(() => {
    window.requestAnimationFrame(() => root.classList.remove('theme-flip'))
  })
}

export function watchSystemTheme(onChange: (resolved: ResolvedTheme) => void) {
  const query = darkQuery()
  const listener = () => {
    if (readThemeChoice() !== 'system') return
    onChange(query.matches ? 'dark' : 'light')
  }
  query.addEventListener('change', listener)
  return () => query.removeEventListener('change', listener)
}

/** Inline, runs before paint. Keep in sync with THEME_KEY and the default above. */
export const THEME_SCRIPT = `(function(){try{var s=localStorage.getItem('${THEME_KEY}');var d=s==='dark'||(s!=='light'&&window.matchMedia('(prefers-color-scheme: dark)').matches);var r=document.documentElement;if(d)r.classList.add('dark');else r.classList.remove('dark');}catch(e){}})()`
