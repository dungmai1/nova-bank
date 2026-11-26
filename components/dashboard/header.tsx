'use client'

import { useEffect, useRef, useState } from 'react'
import Link from 'next/link'
import { useRouter } from 'next/navigation'
import ThemeToggle from '@/components/app/theme-toggle'
import {
  Bell,
  Eye,
  EyeOff,
  History,
  LogOut,
  Menu,
  Search,
  Settings,
  User,
  Workflow,
} from 'lucide-react'

interface DashboardHeaderProps {
  menuOpen: boolean
  onMenuClick: () => void
  showBalance: boolean
  onToggleBalance: () => void
  userName?: string
  onLogout?: () => void
}

export default function DashboardHeader({
  menuOpen,
  onMenuClick,
  showBalance,
  onToggleBalance,
  userName = 'Khách hàng',
  onLogout,
}: DashboardHeaderProps) {
  const router = useRouter()
  const [userMenuOpen, setUserMenuOpen] = useState(false)
  const menuRef = useRef<HTMLDivElement>(null)
  const triggerRef = useRef<HTMLButtonElement>(null)
  const parts = userName.trim().split(/\s+/)
  const shortName = parts.length > 1 ? `${parts[0]} ${parts[parts.length - 1][0]}.` : userName
  const initials =
    parts.length > 1
      ? `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase()
      : userName.slice(0, 2).toUpperCase()

  const handleSearch = (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    const query = new FormData(event.currentTarget).get('q')
    const value = typeof query === 'string' ? query.trim() : ''
    router.push(value ? `/transactions?q=${encodeURIComponent(value)}` : '/transactions')
  }

  useEffect(() => {
    if (!userMenuOpen) return
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setUserMenuOpen(false)
    }
    const onPointerDown = (event: PointerEvent) => {
      const target = event.target as Node
      if (!menuRef.current?.contains(target) && !triggerRef.current?.contains(target)) {
        setUserMenuOpen(false)
      }
    }
    document.addEventListener('keydown', onKeyDown)
    document.addEventListener('pointerdown', onPointerDown)
    menuRef.current
      ?.querySelector<HTMLElement>('#user-menu-panel a, #user-menu-panel button')
      ?.focus()
    return () => {
      document.removeEventListener('keydown', onKeyDown)
      document.removeEventListener('pointerdown', onPointerDown)
      triggerRef.current?.focus()
    }
  }, [userMenuOpen])

  return (
    <header className="app-topbar">
      <div className="topbar-brand">
        <button
          type="button"
          onClick={onMenuClick}
          className="icon-btn topbar-menu"
          aria-label={menuOpen ? 'Đóng điều hướng' : 'Mở điều hướng'}
          aria-expanded={menuOpen}
          aria-controls="app-rail"
        >
          <Menu size={18} aria-hidden />
        </button>
        <Link href="/dashboard" className="brand" aria-label="NOVA BANK, về trang tổng quan">
          <span className="brand__mark" aria-hidden>
            N
          </span>
          <span className="brand__text">
            <span className="brand__name">NOVA BANK</span>
            <span className="brand__sub">Internet Banking</span>
          </span>
        </Link>
      </div>

      <div className="topbar-actions">
        <form className="topbar-search" role="search" onSubmit={handleSearch}>
          <Search size={16} aria-hidden />
          <label htmlFor="topbar-search" className="visually-hidden">
            Tìm giao dịch
          </label>
          <input
            id="topbar-search"
            type="search"
            placeholder="Tìm giao dịch, người nhận..."
            name="q"
            autoComplete="off"
          />
        </form>

        <ThemeToggle />

        <button
          type="button"
          onClick={onToggleBalance}
          className="icon-btn"
          aria-label={showBalance ? 'Ẩn số dư' : 'Hiển thị số dư'}
          aria-pressed={!showBalance}
        >
          {showBalance ? <Eye size={18} aria-hidden /> : <EyeOff size={18} aria-hidden />}
        </button>

        <Link href="/notifications" className="icon-btn" aria-label="Thông báo">
          <Bell size={18} aria-hidden />
        </Link>

        <Link href="/settings" className="icon-btn hide-sm" aria-label="Cài đặt">
          <Settings size={18} aria-hidden />
        </Link>

        <div className="user-menu" ref={menuRef}>
          <button
            type="button"
            ref={triggerRef}
            onClick={() => setUserMenuOpen(!userMenuOpen)}
            className="user-menu__trigger"
            aria-expanded={userMenuOpen}
            aria-controls="user-menu-panel"
          >
            <span className="avatar" aria-hidden>
              {initials}
            </span>
            <span className="user-menu__name hide-sm">{shortName}</span>
          </button>

          {userMenuOpen && (
            <div className="user-menu__panel" id="user-menu-panel">
              <div className="user-menu__head">
                <p className="user-menu__full">{userName}</p>
                <p className="user-menu__meta">NOVA BANK, Internet Banking</p>
              </div>
              <Link href="/profile" className="user-menu__item" onClick={() => setUserMenuOpen(false)}>
                <User size={15} aria-hidden />
                Hồ sơ cá nhân
              </Link>
              <Link href="/security" className="user-menu__item" onClick={() => setUserMenuOpen(false)}>
                <Settings size={15} aria-hidden />
                Bảo mật
              </Link>
              <Link href="/login-history" className="user-menu__item" onClick={() => setUserMenuOpen(false)}>
                <History size={15} aria-hidden />
                Lịch sử đăng nhập
              </Link>
              <Link href="/how-it-works" className="user-menu__item" onClick={() => setUserMenuOpen(false)}>
                <Workflow size={15} aria-hidden />
                Cách hệ thống chạy
              </Link>
              <button
                type="button"
                className="user-menu__item user-menu__item--danger"
                onClick={() => {
                  if (onLogout) {
                    onLogout()
                  } else {
                    window.location.href = '/login'
                  }
                }}
              >
                <LogOut size={15} aria-hidden />
                Đăng xuất
              </button>
            </div>
          )}
        </div>
      </div>
    </header>
  )
}
