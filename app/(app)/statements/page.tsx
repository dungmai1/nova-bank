'use client'

import { useCallback, useEffect, useState } from 'react'
import Link from 'next/link'
import { useRouter } from 'next/navigation'
import { AlertCircle, Check, Download, FileText } from 'lucide-react'
import PageHeader from '@/components/app/page-header'
import { EmptyState } from '@/components/ui/affect/empty-state-clean'
import { api, clearSession, type TransactionItem, type TransactionListResponse } from '@/lib/api'
import { errorMessage, isAuthError } from '@/lib/errors'
import { downloadCsv } from '@/lib/export'
import { formatDate, formatDateTime, formatTime, formatVnd, transferStatusLabel } from '@/lib/format'

type Period = '30' | '90' | '365' | 'all'

const periodDays: Record<Exclude<Period, 'all'>, number> = { '30': 30, '90': 90, '365': 365 }

const isoDaysAgo = (days: number) => new Date(Date.now() - days * 86_400_000).toISOString()

const periodLabels: Record<Period, string> = {
  '30': '30 ngày',
  '90': '3 tháng',
  '365': '12 tháng',
  all: 'Tất cả',
}

export default function StatementsPage() {
  const router = useRouter()
  const [period, setPeriod] = useState<Period>('30')
  const [items, setItems] = useState<TransactionItem[] | undefined>()
  const [totals, setTotals] = useState<TransactionListResponse['totals']>({
    incoming: 0,
    outgoing: 0,
    count: 0,
  })
  const [balances, setBalances] = useState({ opening: 0, closing: 0 })
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const load = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const response = await api.transactions({
        limit: 100,
        from: period === 'all' ? undefined : isoDaysAgo(periodDays[period]),
      })
      setItems(response.items)
      setTotals(response.totals)
      setBalances({
        opening: Number(response.openingBalance),
        closing: Number(response.closingBalance),
      })
    } catch (err) {
      if (isAuthError(err)) {
        clearSession()
        router.replace('/login')
        return
      }
      setError(errorMessage(err, 'Không thể tải sao kê.'))
    } finally {
      setLoading(false)
    }
  }, [router, period])

  useEffect(() => {
    load()
  }, [load])

  const filtered = items ?? []
  const incoming = Number(totals.incoming)
  const outgoing = Number(totals.outgoing)

  const exportStatement = () => {
    downloadCsv(`nova-sao-ke-${new Date().toISOString().slice(0, 10)}.csv`, [
      ['Sao kê NOVA BANK', `Kỳ ${periodLabels[period]}`],
      [],
      ['Thời gian', 'Mã tham chiếu', 'Đối tác', 'Nội dung', 'Số tiền', 'Số dư sau', 'Trạng thái'],
      ...filtered.map((transaction) => [
        formatDateTime(transaction.completedAt),
        transaction.reference,
        transaction.counterparty.name,
        transaction.description || transaction.note || '',
        transaction.direction === 'INCOMING' ? Number(transaction.amount) : -Number(transaction.amount),
        Number(transaction.balanceAfter),
        transferStatusLabel(transaction.status),
      ]),
      [],
      ['Số dư đầu kỳ', balances.opening],
      ['Tổng vào', incoming],
      ['Tổng ra', outgoing],
      ['Số dư cuối kỳ', balances.closing],
    ])
  }

  return (
    <>
      <PageHeader
        title="Sao kê"
        description="Xem và tải lịch sử giao dịch của tất cả tài khoản."
        actions={
          <div className="page-actions">
            <button type="button" className="btn btn--primary" onClick={exportStatement} disabled={!filtered.length || loading}>
              <Download size={15} aria-hidden />
              Tải CSV
            </button>
          </div>
        }
      />

      {error && (
        <div className="dashboard-alert" role="alert">
          <span className="dashboard-alert__icon">
            <AlertCircle size={18} aria-hidden />
          </span>
          <div>
            <p className="dashboard-alert__title">Không tải được sao kê.</p>
            <p>{error}</p>
          </div>
          <button type="button" className="btn btn--quiet" onClick={load}>Thử lại</button>
        </div>
      )}

      <div className="filter-bar">
        <div className="tabs" role="group" aria-label="Kỳ sao kê">
          {(Object.keys(periodLabels) as Period[]).map((value) => (
            <button
              key={value}
              type="button"
              className="tab"
              aria-pressed={period === value}
              onClick={() => setPeriod(value)}
            >
              {periodLabels[value]}
            </button>
          ))}
        </div>
        <p className="filter-count">
          {loading ? 'Đang tải…' : `${filtered.length} giao dịch`}
        </p>
      </div>

      <div className="stat-row">
        <div className="sheet stat">
          <p className="stat__label">Tổng tiền vào</p>
          <p className="stat__value stat__value--in">{formatVnd(incoming)}</p>
        </div>
        <div className="sheet stat">
          <p className="stat__label">Tổng tiền ra</p>
          <p className="stat__value">{formatVnd(outgoing)}</p>
        </div>
        <div className="sheet stat">
          <p className="stat__label">Số dư cuối kỳ</p>
          <p className="stat__value">{formatVnd(balances.closing)}</p>
        </div>
      </div>

      <section className="sheet" aria-labelledby="statement-title">
        <div className="sheet__head">
          <h2 id="statement-title" className="sheet__title">
            Sao kê {periodLabels[period].toLowerCase()}
          </h2>
          <FileText size={17} aria-hidden />
        </div>

        <table className="ledger ledger--statement">
          <caption className="visually-hidden">
            Sao kê giao dịch theo kỳ đã chọn, gồm thời gian, đối tác, nội dung, số tiền và trạng thái.
          </caption>
          <thead>
            <tr>
              <th scope="col" className="ledger__date">Ngày</th>
              <th scope="col">Đối tác</th>
              <th scope="col" className="ledger__note">Nội dung</th>
              <th scope="col" className="num">Số tiền</th>
              <th scope="col" className="num">Số dư sau</th>
              <th scope="col">Trạng thái</th>
            </tr>
          </thead>
          <tbody>
            {loading ? (
              [0, 1, 2, 3].map((row) => (
                <tr key={row} aria-hidden>
                  <td className="ledger__date"><span className="skeleton skeleton--pulse skeleton--row" /></td>
                  <td><span className="skeleton skeleton--pulse skeleton--row" /></td>
                  <td className="ledger__note"><span className="skeleton skeleton--pulse skeleton--row" /></td>
                  <td className="num"><span className="skeleton skeleton--pulse skeleton--row" /></td>
                  <td><span className="skeleton skeleton--pulse skeleton--chip" /></td>
                </tr>
              ))
            ) : filtered.length === 0 ? (
              <tr>
                <td colSpan={6}>
                  <EmptyState
                    title="Chưa có giao dịch trong kỳ này."
                    text="Chọn kỳ dài hơn hoặc thực hiện giao dịch đầu tiên."
                    action={<Link href="/transfers" className="btn btn--quiet">Chuyển tiền</Link>}
                  />
                </td>
              </tr>
            ) : (
              filtered.map((transaction) => {
                const incomingTransaction = transaction.direction === 'INCOMING'
                return (
                  <tr key={transaction.id}>
                    <td className="ledger__date">
                      <time dateTime={transaction.completedAt}>{formatDate(transaction.completedAt)}</time>
                      <span className="ledger__time">{formatTime(transaction.completedAt)}</span>
                    </td>
                    <td className="ledger__partner">{transaction.counterparty.name}</td>
                    <td className="ledger__note">{transaction.description || transaction.note || '—'}</td>
                    <td className={`num ledger__amount ${incomingTransaction ? 'amount--in' : 'amount--out'}`}>
                      {incomingTransaction ? '+' : '-'}
                      {formatVnd(transaction.amount)}
                    </td>
                    <td className="num ledger__balance">
                      <span className="ledger__balance-label">Số dư sau </span>
                      {formatVnd(transaction.balanceAfter)}
                    </td>
                    <td className="ledger__status">
                      {transaction.status === 'COMPLETED' ? (
                        <span className="tx-state tx-state--ok">
                          <Check size={13} aria-hidden />
                          {transferStatusLabel(transaction.status)}
                        </span>
                      ) : (
                        <span className="chip chip--error">
                          {transferStatusLabel(transaction.status)}
                        </span>
                      )}
                    </td>
                  </tr>
                )
              })
            )}
          </tbody>
        </table>

        <p className="sheet__foot">
          Số dư đầu kỳ {formatVnd(balances.opening)} + phát sinh ròng {formatVnd(incoming - outgoing)} ={' '}
          {formatVnd(balances.closing)}. Tổng tính trên toàn kỳ; bảng hiển thị tối đa 100 giao dịch gần
          nhất. Tệp CSV dùng UTF-8 và mở được bằng Excel.
        </p>
      </section>
    </>
  )
}
