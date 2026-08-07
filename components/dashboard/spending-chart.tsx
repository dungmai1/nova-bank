'use client'

import { useState } from 'react'
import { TrendingUp, TrendingDown } from 'lucide-react'

interface ChartData {
  period: string
  income: number
  expense: number
}

const chartDataByPeriod = {
  '7-days': [
    { period: 'T2', income: 3_000_000, expense: 1_200_000 },
    { period: 'T3', income: 2_500_000, expense: 1_800_000 },
    { period: 'T4', income: 4_200_000, expense: 2_100_000 },
    { period: 'T5', income: 3_800_000, expense: 1_500_000 },
    { period: 'T6', income: 5_000_000, expense: 2_300_000 },
    { period: 'T7', income: 3_500_000, expense: 1_900_000 },
    { period: 'CN', income: 2_800_000, expense: 1_100_000 },
  ],
  '30-days': [
    { period: 'Tuần 1', income: 10_000_000, expense: 4_500_000 },
    { period: 'Tuần 2', income: 12_500_000, expense: 5_200_000 },
    { period: 'Tuần 3', income: 11_800_000, expense: 6_100_000 },
    { period: 'Tuần 4', income: 13_200_000, expense: 5_800_000 },
  ],
  '3-months': [
    { period: 'Tháng 6', income: 45_000_000, expense: 22_000_000 },
    { period: 'Tháng 7', income: 48_500_000, expense: 24_300_000 },
    { period: 'Tháng 8', income: 42_000_000, expense: 20_100_000 },
  ],
  '12-months': [
    { period: 'T1', income: 42_000_000, expense: 19_500_000 },
    { period: 'T2', income: 45_300_000, expense: 21_200_000 },
    { period: 'T3', income: 48_900_000, expense: 23_400_000 },
    { period: 'T4', income: 44_500_000, expense: 20_800_000 },
    { period: 'T5', income: 51_200_000, expense: 25_600_000 },
    { period: 'T6', income: 45_000_000, expense: 22_000_000 },
    { period: 'T7', income: 48_500_000, expense: 24_300_000 },
    { period: 'T8', income: 42_000_000, expense: 20_100_000 },
    { period: 'T9', income: 46_800_000, expense: 23_200_000 },
    { period: 'T10', income: 50_100_000, expense: 24_900_000 },
    { period: 'T11', income: 47_300_000, expense: 22_600_000 },
    { period: 'T12', income: 43_000_000, expense: 21_300_000 },
  ],
}

export default function SpendingChart() {
  const [period, setPeriod] = useState<'7-days' | '30-days' | '3-months' | '12-months'>('30-days')
  const data = chartDataByPeriod[period]

  const maxValue = Math.max(
    ...data.flatMap((d) => [d.income, d.expense])
  )

  const getBarHeight = (value: number) => {
    return (value / maxValue) * 100
  }

  const formatCurrency = (amount: number) => {
    return new Intl.NumberFormat('vi-VN', {
      notation: 'compact',
      compactDisplay: 'short',
    }).format(amount)
  }

  const totalIncome = data.reduce((sum, d) => sum + d.income, 0)
  const totalExpense = data.reduce((sum, d) => sum + d.expense, 0)
  const balance = totalIncome - totalExpense

  return (
    <div className="bg-white rounded-lg border border-gray-200 p-6">
      {/* Header */}
      <div className="flex items-center justify-between mb-6">
        <h3 className="font-semibold text-base text-gray-900">Dòng tiền</h3>
        <div className="flex items-center gap-2">
          {[
            { label: '7 ngày', value: '7-days' as const },
            { label: '30 ngày', value: '30-days' as const },
            { label: '3 tháng', value: '3-months' as const },
            { label: '12 tháng', value: '12-months' as const },
          ].map((option) => (
            <button
              key={option.value}
              onClick={() => setPeriod(option.value)}
              className={`px-3 py-1.5 text-xs font-medium rounded-full transition-all duration-200 ${
                period === option.value
                  ? 'bg-[#F15A22] text-white shadow-sm'
                  : 'bg-gray-100 text-gray-700 hover:bg-gray-200'
              }`}
            >
              {option.label}
            </button>
          ))}
        </div>
      </div>

      {/* Summary Stats */}
      <div className="grid grid-cols-3 gap-4 mb-8 pb-6 border-b border-gray-100">
        <div>
          <p className="text-xs font-medium text-gray-600 mb-1">Thu nhập</p>
          <p className="text-xl font-semibold text-emerald-600 flex items-center gap-1">
            <TrendingUp className="w-4 h-4" />
            {formatCurrency(totalIncome)}
          </p>
        </div>
        <div>
          <p className="text-xs font-medium text-gray-600 mb-1">Chi tiêu</p>
          <p className="text-xl font-semibold text-gray-900 flex items-center gap-1">
            <TrendingDown className="w-4 h-4" />
            {formatCurrency(totalExpense)}
          </p>
        </div>
        <div>
          <p className="text-xs font-medium text-gray-600 mb-1">Tiết kiệm</p>
          <p className={`text-xl font-semibold flex items-center gap-1 ${
            balance >= 0 ? 'text-emerald-600' : 'text-red-600'
          }`}>
            {balance >= 0 ? '+' : ''}
            {formatCurrency(balance)}
          </p>
        </div>
      </div>

      {/* Chart */}
      <div className="space-y-5">
        {data.map((item) => (
          <div key={item.period}>
            <div className="flex items-center justify-between mb-2.5">
              <span className="text-sm font-medium text-gray-900">{item.period}</span>
              <div className="flex items-center gap-4 text-xs">
                <span className="flex items-center gap-1.5">
                  <span className="w-2.5 h-2.5 bg-emerald-500 rounded-full"></span>
                  <span className="text-emerald-700 font-medium">{formatCurrency(item.income)}</span>
                </span>
                <span className="flex items-center gap-1.5">
                  <span className="w-2.5 h-2.5 bg-gray-400 rounded-full"></span>
                  <span className="text-gray-700 font-medium">{formatCurrency(item.expense)}</span>
                </span>
              </div>
            </div>

            <div className="flex items-center gap-1 h-6 bg-gray-100 rounded-full overflow-hidden">
              <div
                className="bg-emerald-500 h-full transition-all duration-300"
                style={{ width: `${getBarHeight(item.income)}%` }}
              ></div>
              <div
                className="bg-gray-300 h-full transition-all duration-300"
                style={{ width: `${getBarHeight(item.expense)}%` }}
              ></div>
            </div>
          </div>
        ))}
      </div>

      {/* Footer Note */}
      <p className="text-xs text-gray-500 mt-6 pt-4 border-t border-gray-100">
        Dữ liệu này hiển thị tổng thu nhập và chi tiêu trong kỳ. Một số giao dịch có thể chưa được tính
      </p>
    </div>
  )
}
