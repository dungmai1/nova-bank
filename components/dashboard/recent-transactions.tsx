import { TrendingUp, TrendingDown, ArrowRight } from 'lucide-react'

interface Transaction {
  id: string
  description: string
  amount: number
  type: 'income' | 'expense'
  status: 'success' | 'pending' | 'failed'
  date: string
  time: string
}

const transactions: Transaction[] = [
  {
    id: '1',
    description: 'Nhận tiền từ Nguyễn Văn Nam',
    amount: 5_000_000,
    type: 'income',
    status: 'success',
    date: '2024-08-04',
    time: '14:30',
  },
  {
    id: '2',
    description: 'Thanh toán Internet EVN',
    amount: 350_000,
    type: 'expense',
    status: 'success',
    date: '2024-08-04',
    time: '10:15',
  },
  {
    id: '3',
    description: 'Chuyển khoản sang Trần Hùng',
    amount: 2_000_000,
    type: 'expense',
    status: 'success',
    date: '2024-08-03',
    time: '16:45',
  },
  {
    id: '4',
    description: 'Lương tháng 8',
    amount: 15_000_000,
    type: 'income',
    status: 'success',
    date: '2024-08-01',
    time: '09:00',
  },
  {
    id: '5',
    description: 'Thanh toán hóa đơn điện nước',
    amount: 850_000,
    type: 'expense',
    status: 'success',
    date: '2024-07-31',
    time: '13:20',
  },
]

const getStatusColor = (status: Transaction['status']) => {
  switch (status) {
    case 'success':
      return 'bg-emerald-50 text-emerald-700 border-emerald-200'
    case 'pending':
      return 'bg-amber-50 text-amber-700 border-amber-200'
    case 'failed':
      return 'bg-red-50 text-red-700 border-red-200'
    default:
      return 'bg-gray-50 text-gray-700 border-gray-200'
  }
}

const getStatusText = (status: Transaction['status']) => {
  switch (status) {
    case 'success':
      return 'Thành công'
    case 'pending':
      return 'Đang xử lý'
    case 'failed':
      return 'Thất bại'
    default:
      return status
  }
}

const formatCurrency = (amount: number) => {
  return new Intl.NumberFormat('vi-VN').format(amount)
}

const formatDate = (dateStr: string) => {
  const date = new Date(dateStr + 'T00:00:00')
  const today = new Date()
  const yesterday = new Date(today)
  yesterday.setDate(yesterday.getDate() - 1)

  if (date.toDateString() === today.toDateString()) {
    return 'Hôm nay'
  } else if (date.toDateString() === yesterday.toDateString()) {
    return 'Hôm qua'
  } else {
    return new Intl.DateTimeFormat('vi-VN').format(date)
  }
}

export default function RecentTransactions() {
  return (
    <div className="bg-white rounded-lg border border-gray-200 overflow-hidden">
      {/* Header */}
      <div className="flex items-center justify-between p-6 border-b border-gray-200">
        <h3 className="font-semibold text-base text-gray-900">Giao dịch gần đây</h3>
        <a
          href="#"
          className="text-sm font-medium text-[#F15A22] hover:text-[#E84C1A] transition-colors flex items-center gap-1"
        >
          Xem tất cả
          <ArrowRight className="w-4 h-4" />
        </a>
      </div>

      {/* Transaction List */}
      <div className="divide-y divide-gray-100">
        {transactions.map((transaction) => (
          <div
            key={transaction.id}
            className="flex items-center justify-between p-6 hover:bg-gray-50 transition-colors duration-150"
          >
            {/* Left: Icon and Description */}
            <div className="flex items-start gap-4 flex-1">
              <div
                className={`p-2.5 rounded-lg flex-shrink-0 ${
                  transaction.type === 'income'
                    ? 'bg-emerald-50'
                    : 'bg-gray-100'
                }`}
              >
                {transaction.type === 'income' ? (
                  <TrendingUp className="w-4 h-4 text-emerald-600" />
                ) : (
                  <TrendingDown className="w-4 h-4 text-gray-600" />
                )}
              </div>

              <div className="flex-1 min-w-0">
                <p className="font-medium text-gray-900 text-sm truncate">
                  {transaction.description}
                </p>
                <div className="flex items-center gap-3 mt-1">
                  <span className="text-xs text-gray-500">
                    {formatDate(transaction.date)} • {transaction.time}
                  </span>
                  <span
                    className={`px-2 py-0.5 text-xs font-medium rounded-full border ${getStatusColor(
                      transaction.status
                    )}`}
                  >
                    {getStatusText(transaction.status)}
                  </span>
                </div>
              </div>
            </div>

            {/* Right: Amount */}
            <div className="text-right flex-shrink-0 ml-4">
              <p
                className={`font-semibold text-sm ${
                  transaction.type === 'income'
                    ? 'text-emerald-600'
                    : 'text-gray-900'
                }`}
              >
                {transaction.type === 'income' ? '+' : '-'}
                {formatCurrency(transaction.amount)} ₫
              </p>
            </div>
          </div>
        ))}
      </div>
    </div>
  )
}
