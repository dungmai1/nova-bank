'use client'

import { useState } from 'react'
import { Bell, Settings, LogOut, User, MoreVertical, Eye, EyeOff, TrendingUp, TrendingDown } from 'lucide-react'
import DashboardHeader from '@/components/dashboard/header'
import DashboardSidebar from '@/components/dashboard/sidebar'
import BalanceSummary from '@/components/dashboard/balance-summary'
import QuickActions from '@/components/dashboard/quick-actions'
import RecentTransactions from '@/components/dashboard/recent-transactions'
import SpendingChart from '@/components/dashboard/spending-chart'
import SecurityStatus from '@/components/dashboard/security-status'

export default function DashboardPage() {
  const [sidebarOpen, setSidebarOpen] = useState(false)
  const [showBalance, setShowBalance] = useState(true)

  return (
    <div className="min-h-screen bg-gray-50">
      <DashboardHeader 
        onMenuClick={() => setSidebarOpen(!sidebarOpen)}
        showBalance={showBalance}
        onToggleBalance={() => setShowBalance(!showBalance)}
      />
      
      <div className="flex">
        <DashboardSidebar open={sidebarOpen} onClose={() => setSidebarOpen(false)} />
        
        <main className="flex-1">
          {/* Welcome Section */}
          <section className="bg-white border-b border-gray-200">
            <div className="max-w-7xl mx-auto px-6 py-5">
              <h1 className="text-2xl font-semibold text-gray-900 mb-2">
                Xin chào, Nguyễn Minh Anh
              </h1>
              <div className="text-sm text-gray-600">
                <p>
                  Lần đăng nhập gần nhất: <span className="font-medium text-gray-900">Hôm nay, 09:42</span> — Chrome / Windows
                </p>
              </div>
            </div>
          </section>

          <div className="max-w-7xl mx-auto px-6 py-8 space-y-8">
            {/* Balance Summary */}
            <BalanceSummary showBalance={showBalance} onToggleBalance={() => setShowBalance(!showBalance)} />

            {/* Quick Actions */}
            <QuickActions />

            {/* Main Content Grid */}
            <div className="grid grid-cols-1 lg:grid-cols-3 gap-8">
              {/* Left Column */}
              <div className="lg:col-span-2 space-y-8">
                {/* Recent Transactions */}
                <RecentTransactions />

                {/* Spending Chart */}
                <SpendingChart />
              </div>

              {/* Right Column */}
              <div className="space-y-8">
                {/* Security Status */}
                <SecurityStatus />

                {/* Notifications */}
                <div className="bg-white rounded-lg border border-gray-200 p-6">
                  <h3 className="font-semibold text-gray-900 mb-4">Thông báo gần đây</h3>
                  <div className="space-y-3">
                    <div className="p-4 bg-amber-50 border border-amber-100 rounded-lg hover:bg-amber-100/50 transition-colors">
                      <p className="text-sm font-medium text-amber-900">Giao dịch chuyển khoản</p>
                      <p className="text-xs text-amber-700 mt-1">Chuyển 2.000.000 ₫ thành công</p>
                    </div>
                    <div className="p-4 bg-emerald-50 border border-emerald-100 rounded-lg hover:bg-emerald-100/50 transition-colors">
                      <p className="text-sm font-medium text-emerald-900">Đăng nhập mới</p>
                      <p className="text-xs text-emerald-700 mt-1">Chrome / Windows - 09:42</p>
                    </div>
                    <div className="p-4 bg-blue-50 border border-blue-100 rounded-lg hover:bg-blue-100/50 transition-colors">
                      <p className="text-sm font-medium text-blue-900">Sao kê tháng</p>
                      <p className="text-xs text-blue-700 mt-1">Tháng 8 đã sẵn sàng tải</p>
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </main>
      </div>
    </div>
  )
}
