'use client'

import { useEffect, useRef } from 'react'
import Link from 'next/link'
import { usePathname } from 'next/navigation'
import Brand from '@/components/app/brand'
import {
  ArrowLeftRight,
  Bell,
  CreditCard,
  FileText,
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

const groups = [
  { label: 'Ngân hàng', items: [
    { label: 'Tổng quan', href: '/dashboard', icon: LayoutDashboard },
    { label: 'Tài khoản', href: '/accounts', icon: Wallet },
    { label: 'Chuyển tiền', href: '/transfers', icon: Send },
    { label: 'Người thụ hưởng', href: '/beneficiaries', icon: Users },
    { label: 'Giao dịch', href: '/transactions', icon: ArrowLeftRight },
    { label: 'Sao kê', href: '/statements', icon: FileText },
    { label: 'Thẻ', href: '/cards', icon: CreditCard },
  ] },
  { label: 'Cá nhân', items: [
    { label: 'Thông báo', href: '/notifications', icon: Bell },
    { label: 'Hồ sơ và bảo mật', href: '/profile', icon: Shield, match: ['/security', '/login-history', '/settings'] },
  ] },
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
        <Brand href="/dashboard" className="rail-brand" onClick={onClose} />
        <nav className="rail-nav" aria-label="Trang ngân hàng">
          {groups.map((group) => (
            <div className="rail-group" key={group.label}>
              <p className="rail-eyebrow">{group.label}</p>
              {group.items.map((item) => {
                const Icon = item.icon
                const active = [item.href, ...(item.match ?? [])].some(
                  (path) => pathname === path || pathname.startsWith(`${path}/`),
                )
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
            </div>
          ))}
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
