import { Bell, Menu, LogOut, User, Settings, Eye, EyeOff } from 'lucide-react'
import { useState } from 'react'
import Link from 'next/link'

interface DashboardHeaderProps {
  onMenuClick: () => void
  showBalance: boolean
  onToggleBalance: () => void
}

export default function DashboardHeader({ 
  onMenuClick, 
  showBalance, 
  onToggleBalance 
}: DashboardHeaderProps) {
  const [userMenuOpen, setUserMenuOpen] = useState(false)

  return (
    <header className="bg-white border-b border-gray-200 sticky top-0 z-50">
      <div className="max-w-7xl mx-auto px-6 py-3.5 flex items-center justify-between">
        {/* Left: Logo and Menu */}
        <div className="flex items-center gap-4">
          <button
            onClick={onMenuClick}
            className="lg:hidden p-2 hover:bg-gray-100 rounded-lg transition-colors duration-200"
          >
            <Menu className="w-5 h-5 text-gray-700" />
          </button>
          
          <Link href="/dashboard" className="flex items-center gap-2.5">
            <div className="w-10 h-10 bg-gradient-to-br from-[#F15A22] to-[#E84C1A] rounded-lg flex items-center justify-center shadow-sm">
              <span className="text-white font-bold text-sm">NB</span>
            </div>
            <div className="hidden sm:block">
              <p className="font-bold text-gray-900 text-sm">NOVA BANK</p>
              <p className="text-xs text-gray-500">Internet Banking</p>
            </div>
          </Link>
        </div>

        {/* Center: Search */}
        <div className="hidden md:block flex-1 max-w-xs mx-4">
          <input
            type="text"
            placeholder="Tìm kiếm..."
            className="w-full px-4 py-2 bg-gray-50 border border-gray-200 rounded-lg text-sm focus:outline-none focus:ring-2 focus:ring-[#F15A22] focus:bg-white transition-all"
          />
        </div>

        {/* Right: Actions */}
        <div className="flex items-center gap-2">
          {/* Notifications */}
          <button className="relative p-2 hover:bg-gray-100 rounded-lg transition-colors duration-200">
            <Bell className="w-5 h-5 text-gray-600" />
            <span className="absolute top-1 right-1 w-2 h-2 bg-[#F15A22] rounded-full"></span>
          </button>

          {/* Help */}
          <button className="hidden sm:block p-2 hover:bg-gray-100 rounded-lg transition-colors duration-200">
            <Settings className="w-5 h-5 text-gray-600" />
          </button>

          {/* Balance Toggle */}
          <button
            onClick={onToggleBalance}
            className="hidden sm:block p-2 hover:bg-gray-100 rounded-lg transition-colors duration-200"
            title={showBalance ? 'Ẩn số dư' : 'Hiển thị số dư'}
          >
            {showBalance ? (
              <Eye className="w-5 h-5 text-gray-600" />
            ) : (
              <EyeOff className="w-5 h-5 text-gray-600" />
            )}
          </button>

          {/* User Menu */}
          <div className="relative">
            <button
              onClick={() => setUserMenuOpen(!userMenuOpen)}
              className="flex items-center gap-2 p-1.5 hover:bg-gray-100 rounded-lg transition-colors duration-200"
            >
              <div className="w-8 h-8 bg-gradient-to-br from-[#F15A22] to-[#E84C1A] rounded-full flex items-center justify-center shadow-sm">
                <User className="w-4 h-4 text-white" />
              </div>
              <span className="hidden sm:block text-sm font-medium text-gray-700">Nguyễn M.</span>
            </button>

            {userMenuOpen && (
              <div className="absolute right-0 mt-2 w-48 bg-white rounded-lg border border-gray-200 shadow-lg py-1 z-50">
                <div className="px-4 py-3 border-b border-gray-200">
                  <p className="text-sm font-semibold text-gray-900">Nguyễn Minh Anh</p>
                  <p className="text-xs text-gray-500 mt-0.5">ID: 12345678</p>
                </div>
                <a
                  href="#"
                  className="block px-4 py-2 text-sm text-gray-700 hover:bg-gray-50 transition-colors"
                >
                  Hồ sơ cá nhân
                </a>
                <a
                  href="#"
                  className="block px-4 py-2 text-sm text-gray-700 hover:bg-gray-50 transition-colors"
                >
                  Bảo mật
                </a>
                <a
                  href="#"
                  className="block px-4 py-2 text-sm text-gray-700 hover:bg-gray-50 transition-colors"
                >
                  Lịch sử đăng nhập
                </a>
                <div className="border-t border-gray-200 mt-1">
                  <button
                    onClick={() => {
                      window.location.href = '/login'
                    }}
                    className="w-full px-4 py-2 text-sm text-red-600 hover:bg-red-50 transition-colors flex items-center gap-2"
                  >
                    <LogOut className="w-4 h-4" />
                    Đăng xuất
                  </button>
                </div>
              </div>
            )}
          </div>
        </div>
      </div>
    </header>
  )
}
