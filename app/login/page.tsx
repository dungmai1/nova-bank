'use client'

import { useState } from 'react'
import { Eye, EyeOff, Lock, User, AlertCircle, CheckCircle } from 'lucide-react'
import Link from 'next/link'

export default function LoginPage() {
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [showPassword, setShowPassword] = useState(false)
  const [rememberDevice, setRememberDevice] = useState(false)
  const [isLoading, setIsLoading] = useState(false)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState(false)

  const handleLogin = (e: React.FormEvent) => {
    e.preventDefault()
    setError('')

    // Validation
    if (!username.trim()) {
      setError('Vui lòng nhập tên đăng nhập')
      return
    }
    if (!password.trim()) {
      setError('Vui lòng nhập mật khẩu')
      return
    }

    // Simulate login
    setIsLoading(true)
    setTimeout(() => {
      setSuccess(true)
      setTimeout(() => {
        window.location.href = '/dashboard'
      }, 500)
    }, 1500)
  }

  return (
    <div className="min-h-screen bg-white flex">
      {/* Left Side - Branding */}
      <div className="hidden lg:flex lg:w-1/2 bg-gradient-to-br from-[#F15A22] to-[#E84C1A] flex-col items-center justify-center p-8 relative overflow-hidden">
        <div className="absolute inset-0 opacity-10">
          <div className="absolute top-20 right-20 w-40 h-40 rounded-full border border-white/30"></div>
          <div className="absolute bottom-32 left-20 w-56 h-56 rounded-full border border-white/20"></div>
        </div>
        
        <div className="relative z-10 text-center max-w-md">
          <div className="w-16 h-16 bg-white rounded-lg flex items-center justify-center mx-auto mb-8 shadow-lg">
            <Lock className="w-8 h-8 text-[#001f3f]" />
          </div>
          
          <h1 className="text-4xl font-bold text-white mb-4">NOVA BANK</h1>
          <p className="text-lg text-blue-100 mb-2">Internet Banking</p>
          <p className="text-sm text-blue-50/80">An toàn • Nhanh chóng • Tiện lợi</p>
          
          <div className="mt-12 space-y-4 text-left">
            <div className="flex items-start gap-3">
              <CheckCircle className="w-5 h-5 text-green-300 flex-shrink-0 mt-1" />
              <span className="text-blue-100 text-sm">Bảo mật hàng đầu với mã hóa SSL 256-bit</span>
            </div>
            <div className="flex items-start gap-3">
              <CheckCircle className="w-5 h-5 text-green-300 flex-shrink-0 mt-1" />
              <span className="text-blue-100 text-sm">Truy cập 24/7 từ bất kỳ đâu</span>
            </div>
            <div className="flex items-start gap-3">
              <CheckCircle className="w-5 h-5 text-green-300 flex-shrink-0 mt-1" />
              <span className="text-blue-100 text-sm">Quản lý tài chính cá nhân hiệu quả</span>
            </div>
          </div>
        </div>
      </div>

      {/* Right Side - Login Form */}
      <div className="w-full lg:w-1/2 flex flex-col items-center justify-center px-6 py-12">
        <div className="w-full max-w-md">
          {/* Mobile Header */}
          <div className="lg:hidden mb-8 text-center">
            <div className="w-12 h-12 bg-gradient-to-br from-[#001f3f] to-[#0052a3] rounded-lg flex items-center justify-center mx-auto mb-4 shadow-md">
              <Lock className="w-6 h-6 text-white" />
            </div>
            <h1 className="text-2xl font-bold text-[#001f3f] mb-1">NOVA BANK</h1>
            <p className="text-sm text-gray-600">Internet Banking</p>
          </div>

          <div className="mb-8">
            <h2 className="text-xl font-semibold text-[#001f3f] mb-1">Đăng nhập tài khoản</h2>
            <p className="text-sm text-gray-600">Nhập thông tin đăng nhập của bạn</p>
          </div>

          {/* Error Message */}
          {error && (
            <div className="mb-6 p-4 bg-red-50 border border-red-200 rounded-lg flex items-start gap-3">
              <AlertCircle className="w-5 h-5 text-red-600 flex-shrink-0 mt-0.5" />
              <span className="text-sm text-red-700">{error}</span>
            </div>
          )}

          {/* Success State */}
          {success && (
            <div className="mb-6 p-4 bg-green-50 border border-green-200 rounded-lg flex items-start gap-3">
              <CheckCircle className="w-5 h-5 text-green-600 flex-shrink-0 mt-0.5" />
              <span className="text-sm text-green-700">Đăng nhập thành công! Chuyển hướng...</span>
            </div>
          )}

          {/* Login Form */}
          <form onSubmit={handleLogin} className="space-y-4">
            {/* Username */}
            <div>
              <label htmlFor="username" className="block text-sm font-medium text-gray-700 mb-2">
                Tên đăng nhập / Mã khách hàng
              </label>
              <div className="relative">
                <div className="absolute left-3 top-1/2 -translate-y-1/2">
                  <User className="w-5 h-5 text-gray-400" />
                </div>
                <input
                  id="username"
                  type="text"
                  value={username}
                  onChange={(e) => setUsername(e.target.value)}
                  disabled={isLoading || success}
                  placeholder="Nhập tên đăng nhập"
                  className="w-full pl-10 pr-4 py-3 border border-gray-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-[#F15A22] focus:border-transparent transition-colors disabled:bg-gray-50"
                />
              </div>
            </div>

            {/* Password */}
            <div>
              <label htmlFor="password" className="block text-sm font-medium text-gray-700 mb-2">
                Mật khẩu
              </label>
              <div className="relative">
                <div className="absolute left-3 top-1/2 -translate-y-1/2">
                  <Lock className="w-5 h-5 text-gray-400" />
                </div>
                <input
                  id="password"
                  type={showPassword ? 'text' : 'password'}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  disabled={isLoading || success}
                  placeholder="Nhập mật khẩu"
                  className="w-full pl-10 pr-10 py-3 border border-gray-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-[#F15A22] focus:border-transparent transition-colors disabled:bg-gray-50"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword(!showPassword)}
                  disabled={isLoading || success}
                  className="absolute right-3 top-1/2 -translate-y-1/2 text-gray-400 hover:text-gray-600 disabled:cursor-not-allowed"
                >
                  {showPassword ? (
                    <EyeOff className="w-5 h-5" />
                  ) : (
                    <Eye className="w-5 h-5" />
                  )}
                </button>
              </div>
            </div>

            {/* Remember Device */}
            <div className="flex items-center gap-2">
              <input
                id="remember"
                type="checkbox"
                checked={rememberDevice}
                onChange={(e) => setRememberDevice(e.target.checked)}
                disabled={isLoading || success}
                className="w-4 h-4 rounded border-gray-300 text-[#F15A22] cursor-pointer"
              />
              <label htmlFor="remember" className="text-sm text-gray-700 cursor-pointer">
                Ghi nhớ thiết bị này
              </label>
            </div>

            {/* Forgot Password */}
            <div className="text-right">
              <Link
                href="#"
                className="text-sm font-medium text-[#F15A22] hover:text-[#E84C1A] transition-colors"
              >
                Quên mật khẩu?
              </Link>
            </div>

            {/* Login Button */}
            <button
              type="submit"
              disabled={isLoading || success}
              className="w-full bg-gradient-to-r from-[#F15A22] to-[#E84C1A] hover:from-[#E84C1A] hover:to-[#D53D10] text-white font-medium py-3 rounded-lg transition-all duration-300 flex items-center justify-center gap-2 disabled:opacity-75 disabled:cursor-not-allowed"
            >
              {isLoading ? (
                <>
                  <div className="w-4 h-4 border-2 border-white/30 border-t-white rounded-full animate-spin"></div>
                  <span>Đang xử lý...</span>
                </>
              ) : success ? (
                <>
                  <CheckCircle className="w-4 h-4" />
                  <span>Đăng nhập thành công</span>
                </>
              ) : (
                'Đăng nhập'
              )}
            </button>
          </form>

          {/* Divider */}
          <div className="my-6 flex items-center gap-4">
            <div className="flex-1 h-px bg-gray-200"></div>
            <span className="text-sm text-gray-500">Cần hỗ trợ?</span>
            <div className="flex-1 h-px bg-gray-200"></div>
          </div>

          {/* Support Links */}
          <div className="space-y-2 text-center text-sm">
            <p className="text-gray-700">
              Hotline:{' '}
              <a href="tel:19008888" className="font-medium text-[#0052a3] hover:text-[#001f3f]">
                1900 8888
              </a>
            </p>
            <p className="text-gray-600">Giờ làm việc: 07:00 - 22:00 (hàng ngày)</p>
          </div>

          {/* Footer Links */}
          <div className="mt-8 pt-6 border-t border-gray-200 flex flex-wrap justify-center gap-4 text-xs text-gray-600">
            <a href="#" className="hover:text-[#0052a3] transition-colors">
              Chính sách bảo mật
            </a>
            <span className="text-gray-300">•</span>
            <a href="#" className="hover:text-[#0052a3] transition-colors">
              Điều khoản sử dụng
            </a>
            <span className="text-gray-300">•</span>
            <a href="#" className="hover:text-[#0052a3] transition-colors">
              An toàn giao dịch
            </a>
          </div>

          {/* Security Badge */}
          <div className="mt-6 p-4 bg-blue-50 rounded-lg border border-blue-100 text-center">
            <p className="text-xs text-gray-700">
              🔒 <span className="font-medium">Kết nối an toàn</span>
              <br />
              Mã hóa SSL 256-bit
              <br />
              Không bao giờ chia sẻ mật khẩu hoặc OTP
            </p>
          </div>
        </div>
      </div>
    </div>
  )
}
