import type { Metadata } from 'next'
import Link from 'next/link'
import { ArrowLeft, Phone, ShieldCheck } from 'lucide-react'

export const metadata: Metadata = {
  title: 'Quên mật khẩu | NOVA BANK',
  description: 'Hướng dẫn khôi phục quyền truy cập NOVA BANK.',
}

export default function ForgotPasswordPage() {
  return (
    <main className="support-page" id="main">
      <div className="support-brand">
        <span className="brand__name">NOVA BANK</span>
        <span className="brand__sub">Internet Banking</span>
      </div>

      <section className="sheet support-card" aria-labelledby="forgot-title">
        <span className="support-card__icon">
          <ShieldCheck size={22} aria-hidden />
        </span>
        <h1 id="forgot-title" className="dashboard-title">Quên mật khẩu?</h1>
        <p className="support-card__lead">
          Để bảo vệ tài khoản, NOVA BANK xác minh danh tính qua hotline trước khi cấp lại quyền truy cập.
        </p>

        <ol className="support-steps">
          <li>
            <span className="support-steps__number">1</span>
            <span>
              <strong>Gọi 1900 8888</strong>
              <span>Hotline hoạt động từ 07:00 đến 22:00 mỗi ngày.</span>
            </span>
          </li>
          <li>
            <span className="support-steps__number">2</span>
            <span>
              <strong>Chuẩn bị thông tin</strong>
              <span>Số điện thoại đăng ký và giấy tờ tùy thân của chủ tài khoản.</span>
            </span>
          </li>
          <li>
            <span className="support-steps__number">3</span>
            <span>
              <strong>Xác minh và đặt lại</strong>
              <span>Nhân viên NOVA BANK xác minh và hướng dẫn bạn đặt mật khẩu mới.</span>
            </span>
          </li>
        </ol>

        <div className="support-card__actions">
          <a href="tel:19008888" className="btn btn--primary btn--block">
            <Phone size={16} aria-hidden />
            Gọi 1900 8888
          </a>
          <Link href="/login" className="btn btn--quiet btn--block">
            <ArrowLeft size={16} aria-hidden />
            Về đăng nhập
          </Link>
        </div>
      </section>

      <p className="support-foot">
        Không chia sẻ mật khẩu hoặc OTP với bất kỳ ai, kể cả người tự xưng là nhân viên NOVA BANK.
      </p>
    </main>
  )
}
