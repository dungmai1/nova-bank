'use client'

import { useState } from 'react'
import dynamic from 'next/dynamic'
import { Eye, EyeOff, PiggyBank, Wallet as WalletIcon } from 'lucide-react'
import type { Wallet } from '@/lib/api'

const NovaScene = dynamic(() => import('@/components/three/nova-scene'), { ssr: false })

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
  const [activeIndex, setActiveIndex] = useState(-1)
  const loading = wallets === undefined
  const accounts = wallets ?? []
  const totalBalance = accounts.reduce((sum, wallet) => sum + Number(wallet.balance), 0)
  const currency = accounts[0]?.currency ?? 'VND'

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
            <div className="skeleton skeleton--dark skeleton--pulse position__skeleton-figure" />
            <div className="skeleton skeleton--dark position__skeleton-line" />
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
                <div>
                  <div className="skeleton skeleton--dark skeleton--pulse position__skeleton-line" />
                </div>
                <div className="skeleton skeleton--dark skeleton--pulse position__skeleton-amount" />
              </li>
            ))
          ) : accounts.length === 0 ? (
            <li className="position__empty">
              <p>Chưa có tài khoản.</p>
              <p>Tài khoản thanh toán sẽ xuất hiện sau lần đăng nhập đầu tiên.</p>
            </li>
          ) : (
            accounts.map((account, index) => (
              <li
                className={`position__account${activeIndex === index ? ' is-active' : ''}`}
                key={account.id}
                onPointerEnter={() => setActiveIndex(index)}
                onPointerLeave={() => setActiveIndex(-1)}
              >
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
      </div>

      <div className="position__visual">
        {!loading && accounts.length > 0 && (
          <NovaScene
            mode="orbit"
            accounts={accounts.map((account) => ({ value: Number(account.balance) }))}
            activeIndex={activeIndex}
          />
        )}
      </div>
    </section>
  )
}
