'use client'

import { useState } from 'react'
import Link from 'next/link'
import { useRouter } from 'next/navigation'
import { LogOut, RotateCcw, ShieldCheck } from 'lucide-react'
import PageHeader from '@/components/app/page-header'
import { Badge } from '@/components/ui/affect/badge-clean'
import { useSession } from '@/components/app/session'
import { logout } from '@/lib/api'
import { clearLoginHistory } from '@/lib/local-history'

const READ_KEY = 'nova.notifications.read'

export default function SettingsPage() {
  const router = useRouter()
  const { showBalance, setShowBalance } = useSession()
  const [cleared, setCleared] = useState('')

  const clearLocalData = () => {
    clearLoginHistory()
    window.localStorage.removeItem(READ_KEY)
    setCleared('Đã xóa lịch sử đăng nhập và trạng thái đã đọc trên thiết bị này.')
  }

  const handleLogout = async () => {
    await logout()
    router.replace('/login')
  }

  return (
    <>
      <PageHeader
        title="Cài đặt"
        description="Tùy chọn hiển thị và dữ liệu lưu trên thiết bị của bạn."
        actions={
          <Link href="/security" className="btn btn--quiet">
            <ShieldCheck size={15} aria-hidden />
            Bảo mật
          </Link>
        }
      />

      <div className="settings-grid">
        <section className="sheet" aria-labelledby="display-settings-title">
          <div className="sheet__head">
            <h2 id="display-settings-title" className="sheet__title">Hiển thị</h2>
          </div>
          <div className="settings-list">
            <label className="setting-row" htmlFor="setting-balance">
              <span>
                <span className="setting-row__title">Hiển thị số dư khi mở ứng dụng</span>
                <span className="setting-row__text">Áp dụng cho tổng quan, tài khoản và chuyển tiền.</span>
              </span>
              <input
                id="setting-balance"
                type="checkbox"
                className="switch"
                checked={showBalance}
                onChange={(event) => setShowBalance(event.target.checked)}
              />
            </label>

            <div className="setting-row">
              <span>
                <span className="setting-row__title">Ngôn ngữ</span>
                <span className="setting-row__text">Tiếng Việt</span>
              </span>
              <Badge>Đang dùng</Badge>
            </div>

            <div className="setting-row">
              <span>
                <span className="setting-row__title">Đơn vị tiền tệ</span>
                <span className="setting-row__text">VNĐ, định dạng vi-VN</span>
              </span>
              <Badge>VND</Badge>
            </div>
          </div>
        </section>

        <section className="sheet" aria-labelledby="device-settings-title">
          <div className="sheet__head">
            <h2 id="device-settings-title" className="sheet__title">Dữ liệu trên thiết bị</h2>
          </div>
          <div className="sheet__body settings-device">
            <p className="setting-row__text">
              Lịch sử đăng nhập và trạng thái đã đọc của thông báo chỉ được lưu trên trình duyệt này.
            </p>
            <button type="button" className="btn btn--quiet btn--block" onClick={clearLocalData}>
              <RotateCcw size={15} aria-hidden />
              Xóa dữ liệu trên thiết bị
            </button>
            {cleared && <p className="settings-feedback" role="status">{cleared}</p>}
            <button type="button" className="btn btn--text" onClick={handleLogout}>
              <LogOut size={15} aria-hidden />
              Đăng xuất khỏi thiết bị này
            </button>
          </div>
        </section>
      </div>
    </>
  )
}
