'use client'

import { useCallback, useEffect, useState } from 'react'
import Link from 'next/link'
import { useParams, useRouter } from 'next/navigation'
import { AlertCircle, ArrowLeft, Check, Copy } from 'lucide-react'
import PageHeader from '@/components/app/page-header'
import { Badge } from '@/components/ui/affect/badge-clean'
import { api, clearSession, type TransactionItem } from '@/lib/api'
import { errorMessage, isAuthError } from '@/lib/errors'
import { formatDateTime, formatVnd, transferStatusLabel } from '@/lib/format'

export default function TransactionDetailPage() {
  const params = useParams<{ id: string }>()
  const router = useRouter()
  const [transaction, setTransaction] = useState<TransactionItem | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [copied, setCopied] = useState(false)

  const load = useCallback(async () => {
    if (!params?.id) return
    setLoading(true)
    setError('')
    try {
      setTransaction(await api.transactionById(params.id))
    } catch (err) {
      if (isAuthError(err)) {
        clearSession()
        router.replace('/login')
        return
      }
      setError(errorMessage(err, 'Không tìm thấy giao dịch này.'))
    } finally {
      setLoading(false)
    }
  }, [params?.id, router])

  useEffect(() => {
    load()
  }, [load])

  const copyReference = async () => {
    if (!transaction) return
    try {
      await navigator.clipboard.writeText(transaction.reference)
      setCopied(true)
      window.setTimeout(() => setCopied(false), 1800)
    } catch {
      setCopied(false)
    }
  }

  return (
    <>
      <PageHeader
        title="Chi tiết giao dịch"
        description={transaction ? `Mã tham chiếu ${transaction.reference}` : 'Thông tin đầy đủ của một giao dịch.'}
        actions={
          <Link href="/transactions" className="btn btn--quiet">
            <ArrowLeft size={15} aria-hidden />
            Về danh sách
          </Link>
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
          <button type="button" className="btn btn--quiet" onClick={load}>
            Thử lại
          </button>
        </div>
      )}

      {loading ? (
        <section className="sheet receipt" aria-busy="true" aria-label="Đang tải giao dịch">
          <span className="skeleton skeleton--pulse receipt__skeleton" />
          <span className="skeleton skeleton--pulse skeleton--line" />
          <span className="skeleton skeleton--pulse skeleton--line" />
        </section>
      ) : transaction ? (
        <section className="sheet receipt" aria-labelledby="receipt-title">
          <h2 id="receipt-title" className="visually-hidden">Tóm tắt giao dịch</h2>
          <div className="receipt__top">
            <Badge tone={transaction.direction === 'INCOMING' ? 'info' : 'neutral'}>
              {transaction.type === 'DEPOSIT'
                ? 'Nạp tiền'
                : transaction.direction === 'INCOMING'
                  ? 'Tiền vào'
                  : 'Tiền ra'}
            </Badge>
            <Badge tone={transaction.status === 'COMPLETED' ? 'success' : 'danger'} dot>
              {transferStatusLabel(transaction.status)}
            </Badge>
          </div>

          <p className="receipt__amount">
            {transaction.direction === 'INCOMING' ? '+' : '-'}
            {formatVnd(transaction.amount)}
          </p>
          <p className="receipt__counterparty">
            {transaction.direction === 'INCOMING' ? 'Nhận từ' : 'Chuyển đến'}{' '}
            <strong>{transaction.counterparty.name}</strong>
          </p>

          <dl className="detail-list">
            <div className="detail-row">
              <dt>Đối tác</dt>
              <dd>{transaction.counterparty.name}</dd>
            </div>
            <div className="detail-row">
              <dt>Số điện thoại</dt>
              <dd>{transaction.counterparty.phone || '—'}</dd>
            </div>
            <div className="detail-row">
              <dt>Nội dung</dt>
              <dd>{transaction.description || transaction.note || '—'}</dd>
            </div>
            <div className="detail-row">
              <dt>Thời gian</dt>
              <dd>{formatDateTime(transaction.completedAt)}</dd>
            </div>
            <div className="detail-row">
              <dt>Số dư sau giao dịch</dt>
              <dd>{formatVnd(transaction.balanceAfter)}</dd>
            </div>
            <div className="detail-row">
              <dt>Loại tiền</dt>
              <dd>{transaction.currency}</dd>
            </div>
            <div className="detail-row">
              <dt>Mã tham chiếu</dt>
              <dd className="detail-row__reference">
                <code>{transaction.reference}</code>
                <button type="button" className="icon-btn" onClick={copyReference} aria-label="Sao chép mã tham chiếu">
                  {copied ? <Check size={15} aria-hidden /> : <Copy size={15} aria-hidden />}
                </button>
              </dd>
            </div>
            <div className="detail-row">
              <dt>Kiểm tra gian lận</dt>
              <dd>{transaction.flagged ? 'Đã đánh dấu để kiểm tra, giao dịch vẫn hoàn tất.' : 'Không có cảnh báo.'}</dd>
            </div>
          </dl>

          <div className="receipt__actions">
            <Link href="/transfers" className="btn btn--primary">
              Chuyển khoản mới
            </Link>
            <Link href="/transactions" className="btn btn--quiet">
              Xem tất cả giao dịch
            </Link>
          </div>
        </section>
      ) : (
        <section className="sheet">
          <div className="empty-row">
            <p className="empty-row__title">Không tìm thấy giao dịch.</p>
            <p>Giao dịch có thể không tồn tại hoặc không thuộc tài khoản này.</p>
            <Link href="/transactions" className="btn btn--quiet">Về danh sách</Link>
          </div>
        </section>
      )}
    </>
  )
}
