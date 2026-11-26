'use client'

import { useEffect, useRef, useState } from 'react'
import { Check, Monitor, Moon, Sun } from 'lucide-react'
import {
  THEME_KEY,
  THEME_OPTIONS,
  applyTheme,
  flipTheme,
  readThemeChoice,
  resolveTheme,
  storeThemeChoice,
  watchSystemTheme,
  type ResolvedTheme,
  type ThemeChoice,
} from '@/lib/theme'

const icons = { light: Sun, dark: Moon, system: Monitor } as const

export default function ThemeToggle() {
  const [choice, setChoice] = useState<ThemeChoice>('system')
  const [resolved, setResolved] = useState<ResolvedTheme | null>(null)
  const [open, setOpen] = useState(false)
  const menuRef = useRef<HTMLDivElement>(null)
  const panelRef = useRef<HTMLDivElement>(null)
  const triggerRef = useRef<HTMLButtonElement>(null)

  useEffect(() => {
    const stored = readThemeChoice()
    const value = resolveTheme(stored)
    setChoice(stored)
    setResolved(value)
    applyTheme(value)

    const stopWatchingSystem = watchSystemTheme((next) => {
      setResolved(next)
      flipTheme(() => applyTheme(next))
    })
    const onStorage = (event: StorageEvent) => {
      if (event.key !== THEME_KEY && event.key !== null) return
      const next = readThemeChoice()
      setChoice(next)
      const value = resolveTheme(next)
      setResolved(value)
      applyTheme(value)
    }
    window.addEventListener('storage', onStorage)
    return () => {
      stopWatchingSystem()
      window.removeEventListener('storage', onStorage)
    }
  }, [])

  useEffect(() => {
    if (!open) return
    panelRef.current?.querySelector<HTMLElement>('button')?.focus()
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key !== 'Escape') return
      setOpen(false)
      triggerRef.current?.focus()
    }
    const onPointerDown = (event: PointerEvent) => {
      const target = event.target as Node
      if (!menuRef.current?.contains(target) && !triggerRef.current?.contains(target)) {
        setOpen(false)
      }
    }
    document.addEventListener('keydown', onKeyDown)
    document.addEventListener('pointerdown', onPointerDown)
    return () => {
      document.removeEventListener('keydown', onKeyDown)
      document.removeEventListener('pointerdown', onPointerDown)
    }
  }, [open])

  // `restoreFocus` is true for a keyboard choice (click detail 0) and false for a mouse one:
  // focusing the trigger after a click would light its focus ring for no reason.
  const choose = (next: ThemeChoice, restoreFocus: boolean) => {
    setChoice(next)
    storeThemeChoice(next)
    const value = resolveTheme(next)
    setResolved(value)
    flipTheme(() => applyTheme(value))
    setOpen(false)
    if (restoreFocus) triggerRef.current?.focus()
  }

  // Before mount there is no resolved theme to read, so the trigger keeps one fixed
  // icon; switching it after hydration would be a mismatch, not a feature.
  const TriggerIcon = resolved === 'dark' ? Moon : Sun

  return (
    <div className="theme-menu" ref={menuRef}>
      <button
        type="button"
        ref={triggerRef}
        onClick={() => setOpen(!open)}
        className="icon-btn"
        aria-label="Đổi giao diện"
        aria-expanded={open}
        aria-controls="theme-menu-panel"
      >
        <TriggerIcon size={18} aria-hidden />
      </button>

      {open && (
        <div
          className="theme-menu__panel"
          id="theme-menu-panel"
          role="group"
          aria-label="Giao diện"
          ref={panelRef}
        >
          {THEME_OPTIONS.map((option) => {
            const Icon = icons[option.value]
            const selected = choice === option.value
            return (
              <button
                key={option.value}
                type="button"
                className="theme-menu__item"
                aria-pressed={selected}
                onClick={(event) => choose(option.value, event.detail === 0)}
              >
                <Icon size={15} aria-hidden />
                {option.label}
                {selected && <Check size={15} aria-hidden className="theme-menu__check" />}
              </button>
            )
          })}
        </div>
      )}
    </div>
  )
}
