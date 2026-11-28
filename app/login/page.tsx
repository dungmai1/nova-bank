'use client'

import { useState } from 'react'
import Link from 'next/link'
import {
  AlertCircle,
  Check,
  CheckCircle,
  LogIn,
  Shield,
} from 'lucide-react'
import Brand from '@/components/app/brand'
import { Button } from '@/components/ui/affect/button-clean'
import { Checkbox } from '@/components/ui/affect/checkbox-clean'
import { TextField } from '@/components/ui/affect/text-field-clean'
import { ApiError, login } from '@/lib/api'
import LoginArtwork from './login-artwork'
import styles from './login.module.css'

export default function LoginPage() {
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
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
    <div className={styles.page}>
      <main className={styles.panel} id="main">
        <div className={styles.formWrap}>
          <Brand href="/login" className={styles.brand} />
          <div className={styles.heading}>
            <h1>Đăng nhập tài khoản</h1>
            <p>Nhập số điện thoại hoặc email để vào Nova Bank.</p>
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
            <TextField
              id="username"
              name="username"
              label="Số điện thoại / Email"
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              disabled={isLoading || success}
              autoComplete="username"
              className={styles.field}
              size="lg"
              required
            />

            <TextField
              id="password"
              name="password"
              label="Mật khẩu"
              type="password"
              passwordLabels={{ show: 'Hiện mật khẩu', hide: 'Ẩn mật khẩu' }}
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              disabled={isLoading || success}
              autoComplete="current-password"
              className={styles.field}
              size="lg"
              required
            />

            <div className="login-form-row">
              <Checkbox
                id="remember"
                name="remember"
                label="Ghi nhớ thiết bị này"
                checked={rememberDevice}
                onChange={(e) => setRememberDevice(e.target.checked)}
                disabled={isLoading || success}
                className={styles.remember}
              />
              <Link href="/forgot-password" className="login-forgot">
                Quên mật khẩu?
              </Link>
            </div>

            <Button
              type="submit"
              size="lg"
              loading={isLoading}
              disabled={isLoading || success}
              className={styles.submit}
              icon={success ? <Check /> : <LogIn />}
            >
              {isLoading ? 'Đang xử lý…' : success ? 'Đăng nhập thành công' : 'Đăng nhập'}
            </Button>
          </form>

          <div className="login-demo">
            <div>
              <p className="login-demo__title">Tài khoản demo</p>
              <p className="login-demo__value">0901000001</p>
              <p className="login-demo__value">Mật khẩu: Nova@123456</p>
            </div>
            <Button
              variant="secondary"
              className={styles.demoButton}
              onClick={() => {
                setUsername('0901000001')
                setPassword('Nova@123456')
                setError('')
              }}
              disabled={isLoading || success}
            >
              Điền nhanh
            </Button>
          </div>

          <footer className={styles.foot}>
            <p>Hỗ trợ: <a href="tel:19008888">1900 8888</a> · 07:00–22:00 hằng ngày</p>
            <Link href="/how-it-works">Cách hệ thống chạy</Link>
          </footer>
        </div>
      </main>

      <aside className={styles.intro} aria-label="Giới thiệu Nova Bank">
        <div className={styles.introBody}>
          <p className={styles.kicker}>NGÂN HÀNG CÁ NHÂN</p>
          <h2>Quản lý tiền của bạn, ở một nơi.</h2>
          <p>Xem số dư, chuyển tiền và theo dõi giao dịch từ tài khoản Nova Bank.</p>
          <LoginArtwork />
        </div>
        <p className={styles.safety}><Shield size={14} aria-hidden />Không chia sẻ mật khẩu hoặc OTP.</p>
      </aside>
    </div>
  )
}
