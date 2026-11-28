'use client'

import { useCallback, useEffect, useState } from 'react'
import Link from 'next/link'
import { useRouter } from 'next/navigation'
import { AlertCircle, ArrowRight, CreditCard, Send } from 'lucide-react'
import PageHeader from '@/components/app/page-header'
import EmptyPanel from '@/components/app/empty-panel'
import { Badge } from '@/components/ui/affect/badge-clean'
import { Card } from '@/components/ui/affect/card-clean'
import { useSession } from '@/components/app/session'
import { api, clearSession, type Wallet } from '@/lib/api'
import { errorMessage, isAuthError } from '@/lib/errors'
import { formatDate, formatVnd, maskAccountId, userStatusLabel } from '@/lib/format'

const walletLabel = (type: Wallet['type']) =>
  type === 'SAVINGS' ? 'Tài khoản tiết kiệm' : 'Tài khoản thanh toán'

export default function AccountsPage() {
  const router = useRouter()
  const { showBalance } = useSession()
  const [wallets, setWallets] = useState<Wallet[] | undefined>()
  const [totalBalance, setTotalBalance] = useState(0)
  const [currency, setCurrency] = useState('VND')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const load = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const response = await api.wallets()
      setWallets(response.items)
      setTotalBalance(Number(response.totalBalance))
      setCurrency(response.currency)
    } catch (err) {
      if (isAuthError(err)) {
        clearSession()
        router.replace('/login')
        return
      }
      setError(errorMessage(err, 'Không thể tải danh sách tài khoản.'))
    } finally {
      setLoading(false)
    }
  }, [router])

  useEffect(() => {
    load()
  }, [load])

  return (
    <>
      <PageHeader
        title="Tài khoản"
        description="Số dư và trạng thái của từng tài khoản tại NOVA BANK."
        actions={
          <div className="page-actions">
            <Link href="/statements" className="btn btn--quiet">
              Tải sao kê
            </Link>
            <Link href="/transfers" className="btn btn--primary">
              Chuyển tiền
            </Link>
          </div>
        }
      />

      {error && (
        <div className="dashboard-alert" role="alert">
          <span className="dashboard-alert__icon">
            <AlertCircle size={18} aria-hidden />
          </span>
          <div>
            <p className="dashboard-alert__title">Không tải được tài khoản.</p>
            <p>{error}</p>
          </div>
          <button type="button" className="btn btn--quiet" onClick={load}>
            Thử lại
          </button>
        </div>
      )}

      <section className="board account-total" aria-labelledby="accounts-total-title">
        <div>
          <h2 id="accounts-total-title" className="position__label">
            Tổng số dư của bạn
          </h2>
          <p className="account-total__figure">
            {loading ? (
              <span className="skeleton skeleton--dark skeleton--pulse account-total__skeleton" />
            ) : showBalance ? (
              formatVnd(totalBalance)
            ) : (
              '••••••'
            )}
          </p>
          <p className="account-total__meta">
            {wallets?.length ?? 0} tài khoản, {currency}
          </p>
        </div>
        <div className="account-total__mark" aria-hidden>
          <span />
          <span />
        </div>
      </section>

      {loading ? (
        <div className="account-grid" aria-busy="true" aria-label="Đang tải tài khoản">
          {[0, 1].map((item) => (
            <div className="sheet account-card" key={item}>
              <span className="skeleton skeleton--pulse skeleton--line" />
              <span className="skeleton skeleton--pulse account-card__skeleton" />
              <span className="skeleton skeleton--pulse skeleton--row" />
            </div>
          ))}
        </div>
      ) : wallets && wallets.length > 0 ? (
        <div className="account-grid">
          {wallets.map((wallet) => (
            <Card as="article" className="account-card" key={wallet.id}>
              <div className="account-card__head">
                <div>
                  <h2 className="sheet__title">{walletLabel(wallet.type)}</h2>
                  <p className="account-card__number">{maskAccountId(wallet.id)}</p>
                </div>
                <Badge tone={wallet.status === 'ACTIVE' ? 'success' : 'warning'} dot>
                  {userStatusLabel(wallet.status)}
                </Badge>
              </div>

              <p className="account-card__balance">
                {showBalance ? formatVnd(wallet.balance) : '••••••'}
              </p>

              <dl className="detail-list detail-list--compact">
                <div className="detail-row">
                  <dt>Loại tiền</dt>
                  <dd>{wallet.currency}</dd>
                </div>
                <div className="detail-row">
                  <dt>Mở từ</dt>
                  <dd>{formatDate(wallet.createdAt)}</dd>
                </div>
              </dl>

              <div className="account-card__actions">
                <Link href="/transfers" className="btn btn--quiet btn--block">
                  <Send size={15} aria-hidden />
                  Chuyển tiền
                </Link>
                <Link href="/transactions" className="btn btn--quiet btn--block">
                  Xem giao dịch
                  <ArrowRight size={15} aria-hidden />
                </Link>
              </div>
            </Card>
          ))}
        </div>
      ) : (
        <EmptyPanel
          icon={<CreditCard />}
          title="Chưa có tài khoản."
          text="Tài khoản thanh toán sẽ xuất hiện sau khi hồ sơ được kích hoạt."
          action={<Link href="/profile" className="btn btn--quiet">Xem hồ sơ</Link>}
        />
      )}
    </>
  )
}
