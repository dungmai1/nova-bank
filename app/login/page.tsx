'use client'

import { useState } from 'react'
import dynamic from 'next/dynamic'
import Link from 'next/link'
import {
  AlertCircle,
  Check,
  CheckCircle,
  Eye,
  EyeOff,
  Loader2,
  Shield,
} from 'lucide-react'
import { ApiError, login } from '@/lib/api'

const NovaScene = dynamic(() => import('@/components/three/nova-scene'), { ssr: false })

export default function LoginPage() {
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [showPassword, setShowPassword] = useState(false)
  const [rememberDevice, setRememberDevice] = useState(false)
  const [isLoading, setIsLoading] = useState(false)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState(false)

  const handleLogin = async (e: React.FormEvent) => {
    e.preventDefault()
    setError('')

    if (!username.trim()) {
      setError('Vui lòng nhập số điện thoại hoặc email.')
      return
    }
    if (!password.trim()) {
      setError('Vui lòng nhập mật khẩu.')
      return
    }

    setIsLoading(true)
    try {
      await login(username.trim(), password, rememberDevice)
      setSuccess(true)
      setTimeout(() => {
        window.location.href = '/dashboard'
      }, 400)
    } catch (err) {
      if (err instanceof ApiError) {
        setError(
          err.status === 401
            ? 'Sai thông tin đăng nhập. Vui lòng thử lại.'
            : err.status === 429
              ? 'Bạn đã thử quá nhiều lần. Vui lòng đợi một phút rồi thử lại.'
              : err.message,
        )
      } else {
        setError('Không thể kết nối máy chủ. Vui lòng thử lại.')
      }
    } finally {
      setIsLoading(false)
    }
  }

  return (
    <div className="login-page">
      <section className="login-form-panel" id="main">
        <div className="login-form-wrap">
          <div className="login-form-heading">
            <h1>Đăng nhập tài khoản</h1>
            <p className="login-form-lede">Nhập thông tin đăng nhập của bạn.</p>
          </div>

          {error && (
            <div className="login-alert login-alert--error" role="alert">
              <span className="login-alert__icon">
                <AlertCircle size={16} aria-hidden />
              </span>
              {error}
            </div>
          )}

          {success && (
            <div className="login-alert login-alert--success" role="status">
              <span className="login-alert__icon">
                <CheckCircle size={16} aria-hidden />
              </span>
              Đăng nhập thành công. Đang chuyển hướng…
            </div>
          )}

          <form onSubmit={handleLogin} className="login-form" noValidate>
            <div className="login-field">
              <label htmlFor="username" className="field-label">
                Số điện thoại / Email
              </label>
              <input
                id="username"
                name="username"
                type="text"
                inputMode="text"
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                disabled={isLoading || success}
                placeholder="0901000001"
                autoComplete="username"
                className="field"
                required
                aria-required="true"
              />
            </div>

            <div className="login-field">
              <label htmlFor="password" className="field-label">
                Mật khẩu
              </label>
              <div className="password-wrap">
                <input
                  id="password"
                  name="password"
                  type={showPassword ? 'text' : 'password'}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  disabled={isLoading || success}
                  autoComplete="current-password"
                  className="field password-field"
                  required
                  aria-required="true"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword(!showPassword)}
                  disabled={isLoading || success}
                  className="icon-btn password-toggle"
                  aria-label={showPassword ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
                  aria-pressed={showPassword}
                >
                  {showPassword ? (
                    <EyeOff size={16} aria-hidden />
                  ) : (
                    <Eye size={16} aria-hidden />
                  )}
                </button>
              </div>
            </div>

            <div className="login-form-row">
              <label htmlFor="remember" className="remember">
                <input
                  id="remember"
                  name="remember"
                  type="checkbox"
                  checked={rememberDevice}
                  onChange={(e) => setRememberDevice(e.target.checked)}
                  disabled={isLoading || success}
                  className="checkbox"
                />
                Ghi nhớ thiết bị này
              </label>
              <Link href="/forgot-password" className="login-forgot">
                Quên mật khẩu?
              </Link>
            </div>

            <button
              type="submit"
              disabled={isLoading || success}
              className="btn btn--primary btn--block login-submit"
              aria-busy={isLoading}
            >
              {isLoading ? (
                <>
                  <Loader2 size={16} className="spin-reduced" aria-hidden />
                  Đang xử lý…
                </>
              ) : success ? (
                <>
                  <Check size={16} aria-hidden />
                  Đăng nhập thành công
                </>
              ) : (
                'Đăng nhập'
              )}
            </button>
          </form>

          <div className="login-demo">
            <div>
              <p className="login-demo__title">Tài khoản demo</p>
              <p className="login-demo__value">0901000001</p>
              <p className="login-demo__value">Mật khẩu: Nova@123456</p>
            </div>
            <button
              type="button"
              className="btn btn--text"
              onClick={() => {
                setUsername('0901000001')
                setPassword('Nova@123456')
                setError('')
              }}
              disabled={isLoading || success}
            >
              Điền nhanh
            </button>
          </div>

          <div className="login-support">
            <p className="login-support__title">Cần hỗ trợ?</p>
            <p>
              Hotline: <a href="tel:19008888">1900 8888</a>
            </p>
            <p>Giờ làm việc: 07:00 đến 22:00 (hàng ngày)</p>
          </div>

          <div className="login-links">
            <a href="#">Chính sách bảo mật</a>
            <a href="#">Điều khoản sử dụng</a>
            <Link href="/how-it-works">Cách hệ thống chạy</Link>
          </div>

          <p className="login-security">
            <Shield size={14} aria-hidden />
            Mã hóa SSL 256-bit. Không bao giờ chia sẻ mật khẩu hoặc OTP.
          </p>
        </div>
      </section>

      <aside className="login-visual" aria-label="NOVA BANK Internet Banking">
        <div className="login-visual__copy">
          <p className="wordmark wordmark--board">NOVA BANK</p>
          <p className="login-visual__sub">Internet Banking</p>
        </div>

        <NovaScene mode="orb" />

        <div className="login-visual__foot">
          <p className="login-tagline">An toàn, nhanh chóng, tiện lợi.</p>
          <ul className="login-bullets">
            <li>
              <Check size={15} aria-hidden />
              Bảo mật hàng đầu với mã hóa SSL 256-bit.
            </li>
            <li>
              <Check size={15} aria-hidden />
              Truy cập 24/7 từ bất kỳ đâu.
            </li>
            <li>
              <Check size={15} aria-hidden />
              Quản lý tài chính cá nhân hiệu quả.
            </li>
          </ul>
        </div>
      </aside>
    </div>
  )
}
