'use client'

import Link from 'next/link'
import { ArrowRight, Shield, Settings, UserRound } from 'lucide-react'
import PageHeader from '@/components/app/page-header'
import { Badge } from '@/components/ui/affect/badge-clean'
import { useSession } from '@/components/app/session'
import { formatDate, maskAccountId, userStatusLabel } from '@/lib/format'

const initials = (name?: string) => {
  if (!name) return 'NB'
  return name
    .trim()
    .split(/\s+/)
    .slice(-2)
    .map((part) => part[0])
    .join('')
    .toUpperCase()
}

export default function ProfilePage() {
  const { profile, loadingProfile } = useSession()

  return (
    <>
      <PageHeader
        title="Hồ sơ"
        description="Thông tin định danh và trạng thái tài khoản của bạn."
        actions={
          <Link href="/settings" className="btn btn--quiet">
            <Settings size={15} aria-hidden />
            Cài đặt
          </Link>
        }
      />

      {loadingProfile && !profile ? (
        <section className="sheet profile-card" aria-busy="true">
          <span className="skeleton skeleton--pulse profile-card__skeleton" />
          <span className="skeleton skeleton--pulse skeleton--line" />
          <span className="skeleton skeleton--pulse skeleton--line" />
        </section>
      ) : profile ? (
        <div className="profile-grid">
          <section className="sheet profile-card" aria-labelledby="profile-name">
            <div className="profile-card__identity">
              <span className="profile-avatar" aria-hidden>
                {initials(profile.fullName)}
              </span>
              <div>
                <h2 id="profile-name" className="profile-card__name">{profile.fullName}</h2>
                <p className="profile-card__phone">{profile.phone}</p>
              </div>
            </div>
            <div className="profile-card__chips">
              <Badge tone={profile.kycStatus === 'VERIFIED' ? 'success' : 'warning'} dot>
                KYC {userStatusLabel(profile.kycStatus)}
              </Badge>
              <Badge tone={profile.status === 'ACTIVE' ? 'success' : 'warning'} dot>
                {userStatusLabel(profile.status)}
              </Badge>
              <Badge>Hạng {profile.tier}</Badge>
            </div>

            <dl className="detail-list">
              <div className="detail-row">
                <dt>Họ và tên</dt>
                <dd>{profile.fullName}</dd>
              </div>
              <div className="detail-row">
                <dt>Số điện thoại</dt>
                <dd>{profile.phone}</dd>
              </div>
              <div className="detail-row">
                <dt>Email</dt>
                <dd>{profile.email}</dd>
              </div>
              <div className="detail-row">
                <dt>Mã khách hàng</dt>
                <dd>{maskAccountId(profile.id)}</dd>
              </div>
              <div className="detail-row">
                <dt>Thành viên từ</dt>
                <dd>{formatDate(profile.createdAt)}</dd>
              </div>
            </dl>

            <p className="profile-card__note">
              Thông tin định danh được NOVA BANK quản lý. Liên hệ hotline nếu cần cập nhật.
            </p>
          </section>

          <aside className="profile-side">
            <Link href="/security" className="sheet profile-link">
              <span className="profile-link__icon"><Shield size={18} aria-hidden /></span>
              <span>
                <span className="profile-link__title">Bảo mật tài khoản</span>
                <span className="profile-link__text">Kiểm tra KYC, phiên đăng nhập và thiết bị.</span>
              </span>
              <ArrowRight size={16} aria-hidden />
            </Link>

            <Link href="/login-history" className="sheet profile-link">
              <span className="profile-link__icon"><UserRound size={18} aria-hidden /></span>
              <span>
                <span className="profile-link__title">Lịch sử đăng nhập</span>
                <span className="profile-link__text">Các phiên đăng nhập trên thiết bị này.</span>
              </span>
              <ArrowRight size={16} aria-hidden />
            </Link>

            <section className="note">
              <Shield size={16} aria-hidden />
              <div>
                <h2 className="note__title">Quyền riêng tư</h2>
                <p className="note__text">
                  Không chia sẻ số điện thoại, mã khách hàng hoặc OTP với người khác.
                </p>
              </div>
            </section>
          </aside>
        </div>
      ) : (
        <section className="sheet">
          <div className="empty-row">
            <p className="empty-row__title">Chưa tải được hồ sơ.</p>
            <p>Thử tải lại trang hoặc đăng nhập lại.</p>
          </div>
        </section>
      )}
    </>
  )
}
