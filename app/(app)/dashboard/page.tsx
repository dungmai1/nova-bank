'use client'

import { useCallback, useEffect, useState } from 'react'
import { useRouter } from 'next/navigation'
import Link from 'next/link'
import { AlertCircle, Shield } from 'lucide-react'
import { useSession } from '@/components/app/session'
import BalanceSummary from '@/components/dashboard/balance-summary'
import QuickActions from '@/components/dashboard/quick-actions'
import RecentTransactions, { type Transaction } from '@/components/dashboard/recent-transactions'
import SpendingChart, { type ChartData } from '@/components/dashboard/spending-chart'
import SecurityStatus from '@/components/dashboard/security-status'
import {
  ApiError,
  api,
  clearSession,
  type SpendingPoint,
  type TransactionItem,
  type Wallet,
} from '@/lib/api'

type PeriodKey = '7-days' | '30-days' | '3-months' | '12-months'

const toLocalDate = (date: Date) => {
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${date.getFullYear()}-${month}-${day}`
}

const toTransaction = (transaction: TransactionItem): Transaction => {
  const incoming = transaction.direction === 'INCOMING'
  const completedAt = new Date(transaction.completedAt)
  return {
    id: transaction.id,
    description: transaction.description,
    counterparty: transaction.counterparty.name,
    note: transaction.note ?? undefined,
    amount: Number(transaction.amount),
    type: incoming ? 'income' : 'expense',
    status: transaction.status === 'COMPLETED' ? 'success' : 'failed',
    date: toLocalDate(completedAt),
    time: new Intl.DateTimeFormat('vi-VN', {
      hour: '2-digit',
      minute: '2-digit',
    }).format(completedAt),
  }
}

const toPoint = (point: SpendingPoint): ChartData => ({
  period: point.label,
  income: Number(point.income),
  expense: Number(point.expense),
})

const formatCurrency = (amount: number) => new Intl.NumberFormat('vi-VN').format(amount)

const statusLabel = (value?: string) => {
  if (!value) return 'đang tải'
  if (value === 'ACTIVE') return 'Đang hoạt động'
  if (value === 'VERIFIED') return 'Đã xác minh'
  return value
}

export default function DashboardPage() {
  const router = useRouter()
  const { profile, loadingProfile, showBalance, setShowBalance } = useSession()
  const [wallets, setWallets] = useState<Wallet[] | undefined>()
  const [transactions, setTransactions] = useState<Transaction[] | undefined>()
  const [chartData, setChartData] = useState<Partial<Record<PeriodKey, ChartData[]>> | undefined>()
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(true)

  const loadData = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const [walletData, transferData, s7, s30, s3, s12] = await Promise.all([
        api.wallets(),
        api.transactions({ limit: 6 }),
        api.spending('7d'),
        api.spending('30d'),
        api.spending('3m'),
        api.spending('12m'),
      ])
      setWallets(walletData.items)
      setTransactions(transferData.items.map(toTransaction))
      setChartData({
        '7-days': s7.points.map(toPoint),
        '30-days': s30.points.map(toPoint),
        '3-months': s3.points.map(toPoint),
        '12-months': s12.points.map(toPoint),
      })
    } catch (err) {
      if (err instanceof ApiError && (err.status === 401)) {
        clearSession()
        router.replace('/login')
        return
      }
      setError(
        err instanceof ApiError
          ? err.message
          : 'Không thể tải dữ liệu. Kiểm tra API Gateway đã chạy chưa.',
      )
    } finally {
      setLoading(false)
    }
  }, [router])

  useEffect(() => {
    loadData()
  }, [loadData])

  const firstTransaction = transactions?.[0]
  const firstName = profile?.fullName ?? (loadingProfile ? 'đang tải…' : 'bạn')

  return (
    <>
      <header className="dashboard-head">
              <div>
                <h1 className="dashboard-title">Xin chào, {firstName}</h1>
                <p className="dashboard-sub">
                  Số điện thoại: {profile?.phone ?? 'đang tải'}. Hạng {profile?.tier ?? 'đang tải'}.
                </p>
              </div>
              {profile && (
                <div className="dashboard-meta">
                  <span className="chip chip--neutral">KYC {statusLabel(profile.kycStatus)}</span>
                  <span className="chip chip--ok">{statusLabel(profile.status)}</span>
                </div>
              )}
      </header>

      {error && (
              <div className="dashboard-alert" role="alert">
                <span className="dashboard-alert__icon">
                  <AlertCircle size={18} aria-hidden />
                </span>
                <div>
                  <p className="dashboard-alert__title">Không tải được dữ liệu tài khoản.</p>
                  <p>{error}</p>
                </div>
                <button type="button" className="btn btn--quiet" onClick={loadData}>
                  Thử lại
                </button>
              </div>
            )}

      <div className="dashboard-grid">
        <div className="col-8 dashboard-position">
                <BalanceSummary
                  showBalance={showBalance}
                  onToggleBalance={() => setShowBalance(!showBalance)}
                  wallets={wallets}
                />
              </div>

              <div className="col-4 dashboard-security">
                <SecurityStatus />
              </div>

              <div className="col-8 dashboard-ledger">
                <RecentTransactions
                  transactions={transactions}
                  loading={loading && transactions === undefined}
                />
              </div>

              <div className="col-4 dashboard-stack">
                <QuickActions />

                <section className="sheet" aria-labelledby="notices-title">
                  <div className="sheet__head">
                    <h2 id="notices-title" className="sheet__title">
                      Thông báo gần đây
                    </h2>
                    <Link href="/notifications" className="btn btn--text">
                      Xem tất cả
                    </Link>
                  </div>
                  <div className="notice-list">
                    {loading && transactions === undefined ? (
                      [0, 1, 2].map((row) => (
                        <div className="notice" key={row} aria-hidden>
                          <span className="skeleton skeleton--pulse skeleton--row" />
                          <span className="skeleton skeleton--pulse skeleton--line" />
                        </div>
                      ))
                    ) : (
                      <>
                        <div className="notice">
                          <p className="notice__title">Giao dịch chuyển khoản</p>
                          <p className="notice__text">
                            {firstTransaction
                              ? `${firstTransaction.description}, ${formatCurrency(firstTransaction.amount)} ₫`
                              : 'Chưa có giao dịch nào.'}
                          </p>
                        </div>
                        <div className="notice">
                          <p className="notice__title">Đăng nhập mới</p>
                          <p className="notice__text">
                            {profile
                              ? `${profile.phone}, hạng ${profile.tier}`
                              : 'Đang tải phiên đăng nhập.'}
                          </p>
                        </div>
                      </>
                    )}
                  </div>
                </section>

                <section className="note" aria-labelledby="tip-title">
                  <Shield size={16} aria-hidden />
                  <div>
                    <h2 id="tip-title" className="note__title">
                      Mẹo bảo mật
                    </h2>
                    <p className="note__text">
                      Không chia sẻ mật khẩu hoặc OTP với bất kỳ ai.
                    </p>
                  </div>
                </section>
              </div>

        <div className="col-12 dashboard-flow">
          <SpendingChart
            dataByPeriod={chartData}
            loading={loading && chartData === undefined}
          />
        </div>
      </div>
    </>
  )
}
