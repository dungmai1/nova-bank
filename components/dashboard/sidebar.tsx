import { X, LayoutDashboard, Wallet, Send, Users, History, CreditCard, Bell, Lock } from 'lucide-react'
import Link from 'next/link'
import { usePathname } from 'next/navigation'

interface DashboardSidebarProps {
  open: boolean
  onClose: () => void
}

const navigationItems = [
  {
    label: 'Tổng quan',
    href: '/dashboard',
    icon: LayoutDashboard,
    vietnamese: true,
  },
  {
    label: 'Tài khoản',
    href: '#',
    icon: Wallet,
    vietnamese: true,
  },
  {
    label: 'Chuyển tiền',
    href: '#',
    icon: Send,
    vietnamese: true,
  },
  {
    label: 'Người thụ hưởng',
    href: '#',
    icon: Users,
    vietnamese: true,
  },
  {
    label: 'Giao dịch',
    href: '#',
    icon: History,
    vietnamese: true,
  },
  {
    label: 'Thẻ',
    href: '#',
    icon: CreditCard,
    vietnamese: true,
  },
  {
    label: 'Thông báo',
    href: '#',
    icon: Bell,
    vietnamese: true,
  },
  {
    label: 'Hồ sơ & bảo mật',
    href: '#',
    icon: Lock,
    vietnamese: true,
  },
]

export default function DashboardSidebar({ open, onClose }: DashboardSidebarProps) {
  const pathname = usePathname()

  return (
    <>
      {/* Mobile Overlay */}
      {open && (
        <div
          className="fixed inset-0 bg-black/50 lg:hidden z-40"
          onClick={onClose}
        />
      )}

      {/* Sidebar */}
      <aside
        className={`fixed lg:static top-0 left-0 h-screen w-64 bg-white border-r border-gray-200 transform transition-transform duration-300 z-40 lg:z-auto ${
          open ? 'translate-x-0' : '-translate-x-full lg:translate-x-0'
        }`}
      >
        {/* Header */}
        <div className="flex items-center justify-between p-6 lg:hidden border-b border-gray-200">
          <h2 className="font-bold text-gray-900">NOVA BANK</h2>
          <button
            onClick={onClose}
            className="p-1 hover:bg-gray-100 rounded-lg transition-colors"
          >
            <X className="w-5 h-5 text-gray-700" />
          </button>
        </div>

        {/* Navigation */}
        <nav className="flex-1 p-3 space-y-0.5 overflow-y-auto">
          {navigationItems.map((item) => {
            const Icon = item.icon
            const isActive = pathname === item.href

            return (
              <a
                key={item.href}
                href={item.href}
                onClick={(e) => {
                  if (item.href === '#') {
                    e.preventDefault()
                  }
                  onClose()
                }}
                className={`flex items-center gap-3 px-4 py-2.5 rounded-lg transition-all duration-200 ${
                  isActive
                    ? 'bg-[#F15A22] text-white shadow-sm'
                    : 'text-gray-700 hover:bg-gray-100'
                }`}
              >
                <Icon className="w-4 h-4 flex-shrink-0" />
                <span className="text-sm font-medium">{item.label}</span>
              </a>
            )
          })}
        </nav>

        {/* Footer */}
        <div className="p-4 border-t border-gray-200">
          <div className="p-3.5 bg-amber-50 rounded-lg border border-amber-100">
            <p className="text-xs font-semibold text-amber-900 mb-1.5">Mẹo bảo mật</p>
            <p className="text-xs text-amber-800 leading-relaxed">
              Không chia sẻ mật khẩu hoặc OTP với bất kỳ ai
            </p>
          </div>
        </div>
      </aside>
    </>
  )
}
