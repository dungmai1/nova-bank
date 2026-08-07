import { Send, Users, History, Download } from 'lucide-react'

export default function QuickActions() {
  const actions = [
    { label: 'Chuyển tiền', icon: Send },
    { label: 'Quản lý người thụ hưởng', icon: Users },
    { label: 'Xem giao dịch', icon: History },
    { label: 'Tải sao kê', icon: Download },
  ]

  return (
    <div className="grid grid-cols-2 md:grid-cols-4 gap-3 mt-6">
      {actions.map((action) => {
        const Icon = action.icon

        return (
          <button
            key={action.label}
            className="flex items-center gap-3 px-4 py-3 rounded-lg border border-gray-200 bg-white hover:bg-gray-50 hover:border-[#F15A22]/30 hover:shadow-sm transition-all duration-200 group text-left"
          >
            <Icon className="w-5 h-5 text-[#F15A22] flex-shrink-0 group-hover:scale-110 transition-transform" />
            <span className="text-sm font-medium text-gray-700 group-hover:text-gray-900 truncate">{action.label}</span>
          </button>
        )
      })}
    </div>
  )
}
