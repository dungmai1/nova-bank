import { CheckCircle, AlertCircle, Shield } from 'lucide-react'

interface SecurityItem {
  label: string
  status: 'secured' | 'warning'
  value: string | number
}

const securityItems: SecurityItem[] = [
  {
    label: 'Mật khẩu',
    status: 'secured',
    value: 'Đã cập nhật',
  },
  {
    label: 'Xác thực 2 lớp',
    status: 'secured',
    value: 'Đã bật',
  },
  {
    label: 'Thiết bị đăng nhập',
    status: 'secured',
    value: '2 thiết bị',
  },
  {
    label: 'Đăng nhập gần nhất',
    status: 'secured',
    value: 'Hôm nay',
  },
]

export default function SecurityStatus() {
  return (
    <div className="bg-white rounded-lg border border-gray-200 p-6">
      {/* Header */}
      <div className="flex items-center gap-2 mb-5">
        <Shield className="w-5 h-5 text-[#F15A22]" />
        <h3 className="font-semibold text-gray-900">Trạng thái bảo mật</h3>
      </div>

      {/* Status Indicator */}
      <div className="mb-6 p-4 bg-emerald-50 border border-emerald-100 rounded-lg flex items-start gap-3">
        <CheckCircle className="w-5 h-5 text-emerald-600 flex-shrink-0 mt-0.5" />
        <div>
          <p className="text-sm font-medium text-emerald-900">Tài khoản của bạn an toàn</p>
          <p className="text-xs text-emerald-700 mt-1">Tất cả các biện pháp bảo mật đã được kích hoạt</p>
        </div>
      </div>

      {/* Security Items */}
      <div className="space-y-2.5 mb-6">
        {securityItems.map((item) => (
          <div key={item.label} className="flex items-center justify-between p-3 bg-gray-50 rounded-lg hover:bg-gray-100 transition-colors">
            <div className="flex items-center gap-2">
              {item.status === 'secured' ? (
                <CheckCircle className="w-4 h-4 text-emerald-600 flex-shrink-0" />
              ) : (
                <AlertCircle className="w-4 h-4 text-amber-600 flex-shrink-0" />
              )}
              <span className="text-sm font-medium text-gray-900">{item.label}</span>
            </div>
            <span className="text-xs font-medium text-gray-600">
              {item.value}
            </span>
          </div>
        ))}
      </div>

      {/* Action Button */}
      <button className="w-full px-4 py-2.5 border border-[#F15A22] text-[#F15A22] hover:bg-orange-50 rounded-lg text-sm font-medium transition-colors duration-200">
        Kiểm tra chi tiết bảo mật
      </button>
    </div>
  )
}
