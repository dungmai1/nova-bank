import { useEffect, useState } from 'react'
import Link from 'next/link'
import { CheckCircle, Shield } from 'lucide-react'
import { useSession } from '@/components/app/session'
import { isPersistentSession } from '@/lib/api'
import { userStatusLabel } from '@/lib/format'

export default function SecurityStatus() {
  const { profile, loadingProfile } = useSession()
  const [persistent, setPersistent] = useState(false)

  useEffect(() => {
    setPersistent(isPersistentSession())
  }, [])

  const securityItems = [
    { label: 'Hạng', value: profile?.tier ?? 'Đang tải' },
    { label: 'Phiên hiện tại', value: persistent ? 'Thiết bị này' : 'Phiên tạm' },
  ]

  return (
    <section className="sheet" aria-labelledby="security-title">
      <div className="sheet__head">
        <h2 id="security-title" className="sheet__title">
          Trạng thái bảo mật
        </h2>
        <Shield size={17} aria-hidden />
      </div>
      <div className="sheet__body security-body">
        <div className="security-status">
          <CheckCircle size={18} aria-hidden />
          <div>
            <p className="security-status__title">
              {loadingProfile
                ? 'Đang kiểm tra tài khoản'
                : profile?.kycStatus === 'VERIFIED'
                  ? 'Danh tính đã xác minh'
                  : 'Danh tính đang xác minh'}
            </p>
            <p className="security-status__text">
              {profile
                ? `KYC ${userStatusLabel(profile.kycStatus)}. Tài khoản ${userStatusLabel(profile.status).toLowerCase()}.`
                : 'Thông tin bảo mật sẽ hiển thị sau khi tải hồ sơ.'}
            </p>
          </div>
        </div>

        <dl className="security-list">
          {securityItems.map((item) => (
            <div className="security-row" key={item.label}>
              <dt>{item.label}</dt>
              <dd>{item.value}</dd>
            </div>
          ))}
        </dl>

        <Link href="/security" className="btn btn--quiet btn--block">
          Kiểm tra chi tiết bảo mật
        </Link>
      </div>
    </section>
  )
}
