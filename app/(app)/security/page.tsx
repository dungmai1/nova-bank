'use client'

import { useEffect, useState } from 'react'
import Link from 'next/link'
import { useRouter } from 'next/navigation'
import { ArrowRight, CheckCircle, LogOut, Phone, Shield } from 'lucide-react'
import PageHeader from '@/components/app/page-header'
import { Badge } from '@/components/ui/affect/badge-clean'
import { useSession } from '@/components/app/session'
import { isPersistentSession, logout } from '@/lib/api'
import { formatDateTime, userStatusLabel } from '@/lib/format'
import { getLoginHistory, type LoginEvent } from '@/lib/local-history'

export default function SecurityPage() {
  const router = useRouter()
  const { profile } = useSession()
  const [persistent, setPersistent] = useState(false)
  const [history, setHistory] = useState<LoginEvent[]>([])

  useEffect(() => {
    setPersistent(isPersistentSession())
    setHistory(getLoginHistory())
  }, [])

  const handleLogout = async () => {
    await logout()
    router.replace('/login')
  }

  const latest = history[0]

  return (
    <>
      <PageHeader
        title="Bảo mật"
        description="Trạng thái định danh và phiên đăng nhập của tài khoản."
        actions={
          <Link href="/login-history" className="btn btn--quiet">
            Lịch sử đăng nhập
            <ArrowRight size={15} aria-hidden />
          </Link>
        }
      />

      <div className="security-grid">
        <section className="sheet" aria-labelledby="identity-security-title">
          <div className="sheet__head">
            <h2 id="identity-security-title" className="sheet__title">Định danh</h2>
            <Shield size={17} aria-hidden />
          </div>
          <div className="sheet__body">
            <div className="security-status">
              <CheckCircle size={18} aria-hidden />
              <div>
                <p className="security-status__title">
                  {profile?.kycStatus === 'VERIFIED' ? 'Danh tính đã xác minh' : 'Danh tính đang xác minh'}
                </p>
                <p className="security-status__text">
                  {profile
                    ? `KYC ${userStatusLabel(profile.kycStatus)}. Tài khoản ${userStatusLabel(profile.status).toLowerCase()}.`
                    : 'Đang tải hồ sơ.'}
                </p>
              </div>
            </div>

            <dl className="security-list">
              <div className="security-row">
                <dt>Họ và tên</dt>
                <dd>{profile?.fullName ?? 'Đang tải'}</dd>
              </div>
              <div className="security-row">
                <dt>Số điện thoại</dt>
                <dd>{profile?.phone ?? 'Đang tải'}</dd>
              </div>
              <div className="security-row">
                <dt>Email</dt>
                <dd>{profile?.email ?? 'Đang tải'}</dd>
              </div>
              <div className="security-row">
                <dt>Hạng thành viên</dt>
                <dd>{profile?.tier ?? 'Đang tải'}</dd>
              </div>
            </dl>
          </div>
        </section>

        <section className="sheet" aria-labelledby="session-security-title">
          <div className="sheet__head">
            <h2 id="session-security-title" className="sheet__title">Phiên đăng nhập</h2>
            <Shield size={17} aria-hidden />
          </div>
          <div className="sheet__body">
            <dl className="security-list">
              <div className="security-row">
                <dt>Phiên hiện tại</dt>
                <dd><Badge>{persistent ? 'Ghi nhớ trên thiết bị này' : 'Chỉ trong phiên trình duyệt'}</Badge></dd>
              </div>
              <div className="security-row">
                <dt>Thiết bị gần nhất</dt>
                <dd>{latest ? `${latest.device}, ${latest.browser}` : 'Chưa ghi nhận trên thiết bị này'}</dd>
              </div>
              <div className="security-row">
                <dt>Đăng nhập gần nhất</dt>
                <dd>{latest ? formatDateTime(latest.at) : 'Chưa có dữ liệu'}</dd>
              </div>
            </dl>

            <div className="security-actions">
              <Link href="/settings" className="btn btn--quiet btn--block">
                Tùy chọn hiển thị
              </Link>
              <button type="button" className="btn btn--quiet btn--block" onClick={handleLogout}>
                <LogOut size={15} aria-hidden />
                Đăng xuất khỏi thiết bị này
              </button>
            </div>
          </div>
        </section>
      </div>

      <section className="note note--wide">
        <Phone size={16} aria-hidden />
        <div>
          <h2 className="note__title">Đổi mật khẩu hoặc mở khóa tài khoản</h2>
          <p className="note__text">
            Gọi <a href="tel:19008888">1900 8888</a> để được hỗ trợ, từ 07:00 đến 22:00 mỗi ngày.
          </p>
        </div>
      </section>
    </>
  )
}
