'use client'

import { useEffect, useRef } from 'react'
import Link from 'next/link'
import { usePathname } from 'next/navigation'
import {
  ArrowLeftRight,
  Bell,
  CreditCard,
  LayoutDashboard,
  Send,
  Shield,
  Users,
  Wallet,
  Workflow,
} from 'lucide-react'

interface DashboardSidebarProps {
  open: boolean
  onClose: () => void
}

const items = [
  { label: 'Tổng quan', href: '/dashboard', icon: LayoutDashboard },
  { label: 'Tài khoản', href: '/accounts', icon: Wallet },
  { label: 'Chuyển tiền', href: '/transfers', icon: Send },
  { label: 'Người thụ hưởng', href: '/beneficiaries', icon: Users },
  { label: 'Giao dịch', href: '/transactions', icon: ArrowLeftRight },
  { label: 'Thẻ', href: '/cards', icon: CreditCard },
  { label: 'Thông báo', href: '/notifications', icon: Bell },
  { label: 'Hồ sơ và bảo mật', href: '/profile', icon: Shield, match: ['/profile', '/security', '/login-history', '/settings'] },
]

export default function DashboardSidebar({ open, onClose }: DashboardSidebarProps) {
  const pathname = usePathname()
  const railRef = useRef<HTMLElement>(null)
  const previousFocus = useRef<HTMLElement | null>(null)

  useEffect(() => {
    if (!open) return
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        onClose()
        return
      }
      if (event.key !== 'Tab') return
      const focusable = Array.from(
        railRef.current?.querySelectorAll<HTMLElement>('a[href], button:not([disabled])') ?? [],
      )
      if (focusable.length === 0) return
      const first = focusable[0]
      const last = focusable[focusable.length - 1]
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault()
        last.focus()
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault()
        first.focus()
      }
    }
    document.addEventListener('keydown', onKeyDown)
    return () => document.removeEventListener('keydown', onKeyDown)
  }, [open, onClose])

  useEffect(() => {
    if (!open) return
    previousFocus.current = document.activeElement as HTMLElement | null
    railRef.current?.querySelector<HTMLElement>('a[href]')?.focus()
    return () => previousFocus.current?.focus()
  }, [open])

  return (
    <>
      {open && (
        <button
          type="button"
          className="rail-backdrop"
          aria-label="Đóng điều hướng"
          onClick={onClose}
        />
      )}
      <aside
        className="app-rail"
        id="app-rail"
        data-open={open}
        aria-label="Điều hướng chính"
        ref={railRef}
      >
        <p className="rail-eyebrow">Menu</p>
        <nav className="rail-nav">
          {items.map((item) => {
            const Icon = item.icon
            const active =
              pathname === item.href ||
              pathname.startsWith(`${item.href}/`) ||
              Boolean(item.match?.some((prefix) => pathname === prefix || pathname.startsWith(`${prefix}/`)))
            return (
              <Link
                key={item.label}
                href={item.href}
                className="rail-link"
                aria-current={active ? 'page' : undefined}
                onClick={onClose}
              >
                <span className="rail-link__icon">
                  <Icon size={18} aria-hidden />
                </span>
                <span>{item.label}</span>
              </Link>
            )
          })}
        </nav>

        <div className="rail-foot">
          <Link href="/how-it-works" className="rail-meta" onClick={onClose}>
            <Workflow size={15} aria-hidden />
            Cách hệ thống chạy
          </Link>
          <div className="rail-card">
            <p className="rail-card__title">Cần hỗ trợ?</p>
            <p className="rail-card__text">Hotline 1900 8888<br />07:00 đến 22:00 mỗi ngày</p>
            <a className="rail-card__action" href="tel:19008888">
              Gọi ngân hàng
            </a>
          </div>
        </div>
      </aside>
    </>
  )
}
