import { Eye, EyeOff } from 'lucide-react'

interface BalanceSummaryProps {
  showBalance: boolean
  onToggleBalance: () => void
}

export default function BalanceSummary({ showBalance, onToggleBalance }: BalanceSummaryProps) {
  const totalBalance = 128_450_000
  const accountCount = 2

  const formatCurrency = (amount: number) => {
    return new Intl.NumberFormat('vi-VN').format(amount)
  }

  return (
    <div className="space-y-4">
      {/* Main Balance Card */}
      <div className="bg-gradient-to-br from-[#F15A22] to-[#E84C1A] rounded-2xl p-8 text-white shadow-md">
        <div className="flex items-start justify-between mb-12">
          <div className="flex-1">
            <p className="text-white/60 text-xs uppercase tracking-widest font-medium mb-2">Tổng số dư của bạn</p>
            <h2 className="text-5xl font-bold tracking-tight">
              {showBalance ? (
                <>
                  {formatCurrency(totalBalance)}
                  <span className="text-2xl font-medium ml-2">₫</span>
                </>
              ) : (
                <span className="text-3xl">••••••••</span>
              )}
            </h2>
          </div>
          <button
            onClick={onToggleBalance}
            className="p-2.5 bg-white/15 hover:bg-white/25 rounded-full transition-all duration-200 flex-shrink-0"
            title={showBalance ? 'Ẩn số dư' : 'Hiển thị số dư'}
          >
            {showBalance ? (
              <Eye className="w-5 h-5" />
            ) : (
              <EyeOff className="w-5 h-5" />
            )}
          </button>
        </div>

        <div className="grid grid-cols-2 gap-8">
          <div>
            <p className="text-white/60 text-xs uppercase tracking-widest font-medium mb-2">Khả dụng</p>
            <p className="text-2xl font-semibold">
              {showBalance ? `${formatCurrency(totalBalance)} ₫` : '••••••'}
            </p>
          </div>
          <div>
            <p className="text-white/60 text-xs uppercase tracking-widest font-medium mb-2">Số tài khoản</p>
            <p className="text-2xl font-semibold">{accountCount}</p>
          </div>
        </div>
      </div>

      {/* Account Cards */}
      <div className="grid grid-cols-1 md:grid-cols-2 gap-4 mt-6">
        {/* Current Account */}
        <div className="bg-white rounded-lg border border-gray-200 p-6 hover:border-gray-300 hover:shadow-sm transition-all duration-200">
          <div className="flex items-start justify-between mb-5">
            <div>
              <p className="text-xs font-medium text-gray-500 uppercase tracking-wider mb-1">
                Tài khoản thanh toán
              </p>
              <p className="text-lg font-semibold text-gray-900">**** **** 3821</p>
            </div>
            <div className="px-2.5 py-1 bg-emerald-50 rounded-full">
              <span className="text-xs font-medium text-emerald-700">Hoạt động</span>
            </div>
          </div>

          <div className="space-y-4">
            <div>
              <p className="text-xs text-gray-500 mb-1 font-medium">Số dư</p>
              <p className="text-2xl font-semibold text-gray-900">
                {showBalance ? `${formatCurrency(85_450_000)} ₫` : '••••••••'}
              </p>
            </div>
            <div className="pt-3 border-t border-gray-100">
              <p className="text-xs text-gray-500">
                Tài khoản thanh toán
              </p>
            </div>
          </div>
        </div>

        {/* Savings Account */}
        <div className="bg-white rounded-lg border border-gray-200 p-6 hover:border-gray-300 hover:shadow-sm transition-all duration-200">
          <div className="flex items-start justify-between mb-5">
            <div>
              <p className="text-xs font-medium text-gray-500 uppercase tracking-wider mb-1">
                Tài khoản tiết kiệm
              </p>
              <p className="text-lg font-semibold text-gray-900">**** **** 7192</p>
            </div>
            <div className="px-2.5 py-1 bg-emerald-50 rounded-full">
              <span className="text-xs font-medium text-emerald-700">Hoạt động</span>
            </div>
          </div>

          <div className="space-y-4">
            <div>
              <p className="text-xs text-gray-500 mb-1 font-medium">Số dư</p>
              <p className="text-2xl font-semibold text-gray-900">
                {showBalance ? `${formatCurrency(43_000_000)} ₫` : '••••••••'}
              </p>
            </div>
            <div className="pt-3 border-t border-gray-100">
              <p className="text-xs text-gray-500">
                Lãi suất: 4.2% / năm
              </p>
            </div>
          </div>
        </div>
      </div>
    </div>
  )
}
