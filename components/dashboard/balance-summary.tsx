'use client'

import { useMemo } from 'react'
import { Eye, EyeOff, PiggyBank, Wallet as WalletIcon } from 'lucide-react'
import { Skeleton } from '@/components/ui/affect/skeleton-clean'
import NovaScene from '@/components/three/nova-scene'
import type { Wallet } from '@/lib/api'

interface BalanceSummaryProps {
  showBalance: boolean
  onToggleBalance: () => void
  wallets?: Wallet[]
}

const formatCurrency = (amount: number) => new Intl.NumberFormat('vi-VN').format(amount)

const maskAccount = (id: string) => {
  const digits = id.replace(/-/g, '').slice(-4).toUpperCase()
  return `**** ${digits}`
}

const accountLabel = (type: Wallet['type']) =>
  type === 'SAVINGS' ? 'Tài khoản tiết kiệm' : 'Tài khoản thanh toán'

export default function BalanceSummary({
  showBalance,
  onToggleBalance,
  wallets,
}: BalanceSummaryProps) {
  const loading = wallets === undefined
  const accounts = wallets ?? []
  const totalBalance = accounts.reduce((sum, wallet) => sum + Number(wallet.balance), 0)
  const currency = accounts[0]?.currency ?? 'VND'
  const balances = useMemo(() => wallets?.map(({ balance }) => Number(balance)) ?? [], [wallets])
  const showAllocation = showBalance && balances.some((value) => Number.isFinite(value) && value > 0)

  return (
    <section className="board position" aria-labelledby="position-title">
      <div className="position__main">
        <div className="position__head">
          <h2 id="position-title" className="position__label">
            Tổng số dư của bạn
          </h2>
          <button
            type="button"
            onClick={onToggleBalance}
            className="position__toggle"
            aria-label={showBalance ? 'Ẩn số dư' : 'Hiển thị số dư'}
            aria-pressed={!showBalance}
          >
            {showBalance ? <Eye size={16} aria-hidden /> : <EyeOff size={16} aria-hidden />}
          </button>
        </div>

        {loading ? (
          <div className="position__loading" aria-busy="true" aria-label="Đang tải số dư">
            <Skeleton width="62%" height={42} />
            <Skeleton width="36%" />
          </div>
        ) : (
          <>
            <p className="position__figure">
              {showBalance ? (
                <>
                  {formatCurrency(totalBalance)}
                  <span className="position__unit">₫</span>
                </>
              ) : (
                '••••••'
              )}
            </p>
            <p className="position__meta">
              {accounts.length} tài khoản, {currency}
            </p>
          </>
        )}

        <ul className="position__accounts">
          {loading ? (
            [0, 1].map((row) => (
              <li className="position__account" key={row} aria-hidden>
                <Skeleton width={30} height={30} className="position__account-icon" />
                <Skeleton width="65%" className="position__account-name" />
                <Skeleton width="45%" className="position__account-meta" />
              </li>
            ))
          ) : accounts.length === 0 ? (
            <li className="position__empty">
              <p>Chưa có tài khoản.</p>
              <p>Tài khoản thanh toán sẽ xuất hiện sau lần đăng nhập đầu tiên.</p>
            </li>
          ) : (
            accounts.map((account) => (
              <li className="position__account" key={account.id}>
                <span className="position__account-icon" aria-hidden>
                  {account.type === 'SAVINGS' ? <PiggyBank size={17} /> : <WalletIcon size={17} />}
                </span>
                <div className="position__account-body">
                  <p className="position__account-name">{accountLabel(account.type)}</p>
                  <p className="position__account-meta">
                    <span>{maskAccount(account.id)}</span>
                    <span className="position__account-status">
                      {account.status === 'ACTIVE' ? 'Đang hoạt động' : account.status}
                    </span>
                  </p>
                </div>
                <p className="position__account-balance">
                  {showBalance ? `${formatCurrency(Number(account.balance))} ₫` : '••••'}
                </p>
              </li>
            ))
          )}
        </ul>

        {showAllocation && (
          <div className="position-allocation">
            <div>
              <p className="position-allocation__label">Phân bổ số dư</p>
              <p className="position-allocation__note">Tỷ trọng các tài khoản có số dư dương</p>
            </div>
            <div className="position-allocation__art">
              <NovaScene mode="orbit" balances={balances} />
            </div>
          </div>
        )}
      </div>
    </section>
  )
}
