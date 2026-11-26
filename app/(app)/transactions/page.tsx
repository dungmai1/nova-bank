'use client'

import { Suspense, useCallback, useEffect, useMemo, useState } from 'react'
import Link from 'next/link'
import { useRouter, useSearchParams } from 'next/navigation'
import { AlertCircle, Check, Download, Search, X } from 'lucide-react'
import PageHeader from '@/components/app/page-header'
import { api, clearSession, type TransactionItem } from '@/lib/api'
import { errorMessage, isAuthError } from '@/lib/errors'
import { downloadCsv } from '@/lib/export'
import {
  formatDate,
  formatNumber,
  formatTime,
  formatVnd,
  transferStatusLabel,
} from '@/lib/format'

type Direction = 'all' | 'in' | 'out'

const PAGE_SIZE = 50

const fold = (value: string) =>
  value
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()

const matches = (transaction: TransactionItem, query: string) => {
  if (!query) return true
  const haystack = fold(
    [
      transaction.counterparty.name,
      transaction.counterparty.phone,
      transaction.description,
      transaction.note ?? '',
      transaction.reference,
      transaction.status,
    ].join(' '),
  )
  return haystack.includes(fold(query))
}

function TransactionsContent() {
  const router = useRouter()
  const searchParams = useSearchParams()
  const queryParam = searchParams.get('q') ?? ''
  const [items, setItems] = useState<TransactionItem[] | undefined>()
  const [nextCursor, setNextCursor] = useState<string | null>(null)
  const [query, setQuery] = useState(queryParam)
  const [direction, setDirection] = useState<Direction>('all')
  const [loading, setLoading] = useState(true)
  const [loadingMore, setLoadingMore] = useState(false)
  const [error, setError] = useState('')

  useEffect(() => {
    setQuery(queryParam)
  }, [queryParam])

  const load = useCallback(
    async (cursor?: string) => {
      const appending = Boolean(cursor)
      if (appending) {
        setLoadingMore(true)
      } else {
        setLoading(true)
      }
      setError('')
      try {
        const response = await api.transactions({ limit: PAGE_SIZE, cursor })
        setItems((current) =>
          appending && current ? [...current, ...response.items] : response.items,
        )
        setNextCursor(response.nextCursor)
      } catch (err) {
        if (isAuthError(err)) {
          clearSession()
          router.replace('/login')
          return
        }
        setError(errorMessage(err, 'Không thể tải lịch sử giao dịch.'))
      } finally {
        if (appending) {
          setLoadingMore(false)
        } else {
          setLoading(false)
        }
      }
    },
    [router],
  )

  useEffect(() => {
    load()
  }, [load])

  const visible = useMemo(
    () =>
      (items ?? []).filter((transaction) => {
        if (direction === 'in' && transaction.direction !== 'INCOMING') return false
        if (direction === 'out' && transaction.direction !== 'OUTGOING') return false
        return matches(transaction, query)
      }),
    [items, direction, query],
  )

  const incoming = visible
    .filter((item) => item.direction === 'INCOMING')
    .reduce((sum, item) => sum + Number(item.amount), 0)
  const outgoing = visible
    .filter((item) => item.direction === 'OUTGOING')
    .reduce((sum, item) => sum + Number(item.amount), 0)

  const exportTransactions = () => {
    downloadCsv(`nova-giao-dich-${new Date().toISOString().slice(0, 10)}.csv`, [
      [
        'Mã tham chiếu',
        'Thời gian',
        'Chiều',
        'Đối tác',
        'Số điện thoại',
        'Nội dung',
        'Số tiền',
        'Số dư sau',
        'Trạng thái',
      ],
      ...visible.map((transaction) => [
        transaction.reference,
        transaction.completedAt,
        transaction.direction === 'INCOMING' ? 'Tiền vào' : 'Tiền ra',
        transaction.counterparty.name,
        transaction.counterparty.phone,
        transaction.description || transaction.note || '',
        transaction.direction === 'INCOMING' ? Number(transaction.amount) : -Number(transaction.amount),
        Number(transaction.balanceAfter),
        transferStatusLabel(transaction.status),
      ]),
    ])
  }

  const hasFilters = query !== '' || direction !== 'all'

  return (
    <>
      <PageHeader
        title="Giao dịch"
        description="Toàn bộ tiền vào, tiền ra và tiền nạp, đọc trực tiếp từ sổ cái."
        actions={
          <div className="page-actions">
            <button type="button" className="btn btn--quiet" onClick={exportTransactions} disabled={!visible.length}>
              <Download size={15} aria-hidden />
              Tải CSV
            </button>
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
            <p className="dashboard-alert__title">Không tải được giao dịch.</p>
            <p>{error}</p>
          </div>
          <button type="button" className="btn btn--quiet" onClick={() => load()}>
            Thử lại
          </button>
        </div>
      )}

      <div className="filter-bar">
        <label className="filter-search">
          <Search size={16} aria-hidden />
          <span className="visually-hidden">Tìm giao dịch</span>
          <input
            type="search"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder="Tìm đối tác, nội dung hoặc mã giao dịch"
            className="field"
          />
        </label>

        <div className="tabs" role="group" aria-label="Lọc theo chiều giao dịch">
          {(
            [
              ['all', 'Tất cả'],
              ['in', 'Tiền vào'],
              ['out', 'Tiền ra'],
            ] as const
          ).map(([value, label]) => (
            <button
              key={value}
              type="button"
              className="tab"
              aria-pressed={direction === value}
              onClick={() => setDirection(value)}
            >
              {label}
            </button>
          ))}
        </div>

        {hasFilters && (
          <button
            type="button"
            className="btn btn--text"
            onClick={() => {
              setQuery('')
              setDirection('all')
            }}
          >
            <X size={14} aria-hidden />
            Xóa lọc
          </button>
        )}
      </div>

      <section className="sheet" aria-labelledby="transactions-list-title">
        <div className="sheet__head">
          <h2 id="transactions-list-title" className="sheet__title">
            {loading ? 'Đang tải giao dịch' : `${visible.length} giao dịch`}
          </h2>
          {!loading && (
            <p className="sheet__meta">
              Vào {formatNumber(incoming)} ₫. Ra {formatNumber(outgoing)} ₫ · {items?.length ?? 0} giao dịch đã tải
            </p>
          )}
        </div>

        <table className="ledger">
          <caption className="visually-hidden">
            Danh sách giao dịch, gồm ngày, đối tác, nội dung, số tiền và trạng thái.
          </caption>
          <thead>
            <tr>
              <th scope="col" className="ledger__date">Ngày</th>
              <th scope="col">Đối tác</th>
              <th scope="col" className="ledger__note">Nội dung</th>
              <th scope="col" className="num">Số tiền</th>
              <th scope="col">Trạng thái</th>
            </tr>
          </thead>
          <tbody>
            {loading ? (
              [0, 1, 2, 3, 4].map((row) => (
                <tr key={row} aria-hidden>
                  <td className="ledger__date"><span className="skeleton skeleton--pulse skeleton--row" /></td>
                  <td><span className="skeleton skeleton--pulse skeleton--row" /></td>
                  <td className="ledger__note"><span className="skeleton skeleton--pulse skeleton--row" /></td>
                  <td className="num"><span className="skeleton skeleton--pulse skeleton--row" /></td>
                  <td><span className="skeleton skeleton--pulse skeleton--chip" /></td>
                </tr>
              ))
            ) : visible.length === 0 ? (
              <tr>
                <td colSpan={5}>
                  <div className="empty-row">
                    <p className="empty-row__title">Không có giao dịch phù hợp.</p>
                    <p>Thử xóa bộ lọc hoặc thực hiện giao dịch đầu tiên.</p>
                    {hasFilters ? (
                      <button
                        type="button"
                        className="btn btn--quiet"
                        onClick={() => {
                          setQuery('')
                          setDirection('all')
                        }}
                      >
                        Xóa bộ lọc
                      </button>
                    ) : (
                      <Link href="/transfers" className="btn btn--quiet">Chuyển tiền</Link>
                    )}
                  </div>
                </td>
              </tr>
            ) : (
              visible.map((transaction) => {
                const incomingTransfer = transaction.direction === 'INCOMING'
                return (
                  <tr key={transaction.id}>
                    <td className="ledger__date">
                      <time dateTime={transaction.completedAt}>{formatDate(transaction.completedAt)}</time>
                      <span className="ledger__time">{formatTime(transaction.completedAt)}</span>
                    </td>
                    <td className="ledger__partner">
                      <Link href={`/transactions/${transaction.id}`} className="ledger__link">
                        {transaction.counterparty.name}
                      </Link>
                    </td>
                    <td className="ledger__note">{transaction.description || transaction.note || '—'}</td>
                    <td className={`num ledger__amount ${incomingTransfer ? 'amount--in' : 'amount--out'}`}>
                      {incomingTransfer ? '+' : '-'}
                      {formatVnd(transaction.amount)}
                    </td>
                    <td className="ledger__status">
                      {transaction.type === 'DEPOSIT' && (
                        <span className="chip chip--neutral">Nạp tiền</span>
                      )}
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
                      {transaction.flagged && <span className="chip chip--warn hide-sm">Đã kiểm tra</span>}
                    </td>
                  </tr>
                )
              })
            )}
          </tbody>
        </table>

        {nextCursor && !loading && (
          <div className="sheet__foot">
            <button
              type="button"
              className="btn btn--quiet btn--block"
              onClick={() => load(nextCursor)}
              disabled={loadingMore}
            >
              {loadingMore ? 'Đang tải thêm…' : 'Tải thêm giao dịch'}
            </button>
          </div>
        )}
      </section>
    </>
  )
}

export default function TransactionsPage() {
  return (
    <Suspense fallback={null}>
      <TransactionsContent />
    </Suspense>
  )
}
