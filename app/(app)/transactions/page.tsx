'use client'

import { Suspense, useCallback, useEffect, useMemo, useState } from 'react'
import Link from 'next/link'
import { useRouter, useSearchParams } from 'next/navigation'
import { AlertCircle, ArrowDownLeft, ArrowUpRight, Download, List, Search, X } from 'lucide-react'
import { Badge } from '@/components/ui/affect/badge-clean'
import { Button } from '@/components/ui/affect/button-clean'
import { Card } from '@/components/ui/affect/card-clean'
import { Skeleton } from '@/components/ui/affect/skeleton-clean'
import { TextField } from '@/components/ui/affect/text-field-clean'
import PageHeader from '@/components/app/page-header'
import { api, clearSession, type TransactionItem } from '@/lib/api'
import { errorMessage, isAuthError } from '@/lib/errors'
import { downloadCsv } from '@/lib/export'
import {
  formatDate,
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
            <Button variant="secondary" className="workspace-action" icon={<Download />} onClick={exportTransactions} disabled={!visible.length}>
              Tải CSV
            </Button>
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

      <section className="ledger-overview" aria-labelledby="ledger-overview-title" aria-busy={loading}>
        <h2 id="ledger-overview-title" className="visually-hidden">Tóm tắt kết quả</h2>
        <div className="ledger-metrics">
          {[
            { label: 'Tiền vào', value: formatVnd(incoming), icon: ArrowDownLeft, tone: 'in' },
            { label: 'Tiền ra', value: formatVnd(outgoing), icon: ArrowUpRight, tone: 'out' },
            { label: 'Giao dịch khớp', value: visible.length.toLocaleString('vi-VN'), icon: List, tone: 'count' },
          ].map(({ label, value, icon: Icon, tone }) => (
            <Card key={tone} className="ledger-metric" data-tone={tone}>
              <span className="ledger-metric__label"><Icon size={16} aria-hidden /> {label}</span>
              {loading ? <Skeleton width="72%" height={21} /> : <strong>{value}</strong>}
            </Card>
          ))}
        </div>
      </section>

      <Card className="ledger-tools">
        <TextField
          type="search"
          aria-label="Tìm giao dịch"
          prefix={<Search size={16} aria-hidden />}
          value={query}
          onChange={(event) => setQuery(event.target.value)}
          placeholder="Tìm đối tác, nội dung hoặc mã giao dịch"
          className="workspace-text-field ledger-tools__search"
        />

        <div className="ledger-direction" role="group" aria-label="Lọc theo chiều giao dịch">
          {(
            [
              ['all', 'Tất cả'],
              ['in', 'Tiền vào'],
              ['out', 'Tiền ra'],
            ] as const
          ).map(([value, label]) => (
            <Button
              key={value}
              variant={direction === value ? 'primary' : 'ghost'}
              aria-pressed={direction === value}
              onClick={() => setDirection(value)}
            >
              {label}
            </Button>
          ))}
        </div>

        {hasFilters && (
          <Button variant="ghost" icon={<X />} onClick={() => {
            setQuery('')
            setDirection('all')
          }}>
            Xóa lọc
          </Button>
        )}
      </Card>

      <section className="sheet" aria-labelledby="transactions-list-title">
        <div className="sheet__head">
          <h2 id="transactions-list-title" className="sheet__title">Lịch sử giao dịch</h2>
          {!loading && <p className="sheet__meta">{items?.length ?? 0} giao dịch đã tải</p>}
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
                        <Badge>Nạp tiền</Badge>
                      )}
                      <Badge tone={transaction.status === 'COMPLETED' ? 'success' : 'danger'} dot>
                        {transferStatusLabel(transaction.status)}
                      </Badge>
                      {transaction.flagged && <Badge tone="warning" className="hide-sm">Đã kiểm tra</Badge>}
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
