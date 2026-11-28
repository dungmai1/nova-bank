'use client'

import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import Link from 'next/link'
import { useRouter } from 'next/navigation'
import { AlertCircle, ArrowRight, CheckCircle, Send, ShieldCheck } from 'lucide-react'
import NovaScene from '@/components/three/nova-scene'
import { Badge } from '@/components/ui/affect/badge-clean'
import { Button } from '@/components/ui/affect/button-clean'
import { Card } from '@/components/ui/affect/card-clean'
import { TextField } from '@/components/ui/affect/text-field-clean'
import PageHeader from '@/components/app/page-header'
import { useSession } from '@/components/app/session'
import { api, clearSession, type TransactionItem, type Transfer, type Wallet } from '@/lib/api'
import { errorMessage, isAuthError } from '@/lib/errors'
import { formatVnd, maskAccountId } from '@/lib/format'

const makeKey = () =>
  typeof crypto !== 'undefined' && 'randomUUID' in crypto
    ? crypto.randomUUID()
    : `${Date.now()}-${Math.random().toString(16).slice(2)}`

const reasonLabels: Record<string, string> = {
  amount_above_block_limit: 'Số tiền vượt hạn mức chuyển khoản của NOVA BANK.',
  velocity_exceeded: 'Có quá nhiều giao dịch trong 10 phút gần đây.',
  fan_out_detected: 'Có quá nhiều người nhận khác nhau trong 24 giờ.',
  blocked_recipient: 'Người nhận đang nằm trong danh sách kiểm tra.',
  recipient_not_active: 'Tài khoản người nhận không còn hoạt động.',
  high_amount: 'Số tiền lớn cần được kiểm tra thêm.',
  new_recipient_high_amount: 'Chuyển số tiền lớn cho người nhận lần đầu.',
}

const errorTitle = (code?: string) => {
  if (code === 'insufficient_funds') return 'Số dư không đủ.'
  if (code === 'recipient_not_found') return 'Không tìm thấy người nhận.'
  if (code === 'recipient_inactive' || code === 'recipient_not_active') return 'Người nhận không thể giao dịch.'
  if (code === 'self_transfer') return 'Không thể chuyển cho chính mình.'
  if (code === 'fraud_blocked') return 'Giao dịch bị chặn bởi kiểm tra gian lận.'
  if (code === 'fraud_unavailable') return 'Bộ phận kiểm tra đang bận.'
  if (code === 'idempotency_key_reused' || code === 'request_in_progress') return 'Phiên giao dịch đã được dùng.'
  return 'Không thể thực hiện giao dịch.'
}

export default function TransferPage() {
  const router = useRouter()
  const { showBalance } = useSession()
  const [wallets, setWallets] = useState<Wallet[] | undefined>()
  const [recent, setRecent] = useState<TransactionItem[]>([])
  const [fromWalletId, setFromWalletId] = useState('')
  const [recipientPhone, setRecipientPhone] = useState('')
  const [recipientName, setRecipientName] = useState('')
  const [amount, setAmount] = useState('')
  const [note, setNote] = useState('')
  const [loading, setLoading] = useState(true)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<{ title: string; message: string; reasons: string[] } | null>(null)
  const [receipt, setReceipt] = useState<Transfer | null>(null)
  const idempotencyKey = useRef(makeKey())

  const load = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const [walletData, transferData] = await Promise.all([api.wallets(), api.transactions({ limit: 20 })])
      setWallets(walletData.items)
      setRecent(transferData.items)
      const payment = walletData.items.find((wallet) => wallet.type === 'PAYMENT')
      if (payment) setFromWalletId((current) => current || payment.id)
    } catch (err) {
      if (isAuthError(err)) {
        clearSession()
        router.replace('/login')
        return
      }
      setError({
        title: 'Không tải được tài khoản.',
        message: errorMessage(err, 'Kiểm tra kết nối tới API Gateway.'),
        reasons: [],
      })
    } finally {
      setLoading(false)
    }
  }, [router])

  useEffect(() => {
    load()
    const params = new URLSearchParams(window.location.search)
    const to = params.get('to')
    const name = params.get('name')
    if (to) setRecipientPhone(to)
    if (name) setRecipientName(name)
  }, [load])

  useEffect(() => {
    idempotencyKey.current = makeKey()
  }, [fromWalletId, recipientPhone, amount, note])

  const paymentWallets = useMemo(
    () => (wallets ?? []).filter((wallet) => wallet.type === 'PAYMENT'),
    [wallets],
  )
  const selectedWallet =
    paymentWallets.find((wallet) => wallet.id === fromWalletId) ?? paymentWallets[0]

  const recentPeople = useMemo(() => {
    const map = new Map<string, { name: string; phone: string }>()
    for (const transfer of recent) {
      if (transfer.direction === 'OUTGOING' && !map.has(transfer.counterparty.phone)) {
        map.set(transfer.counterparty.phone, {
          name: transfer.counterparty.name,
          phone: transfer.counterparty.phone,
        })
      }
    }
    return Array.from(map.values()).slice(0, 4)
  }, [recent])

  const numericAmount = Number(amount)
  const valid =
    Boolean(selectedWallet) &&
    numericAmount > 0 &&
    /^(0[0-9]{9}|\+84[0-9]{9})$/.test(recipientPhone.trim()) &&
    !submitting

  const choosePerson = (person: { name: string; phone: string }) => {
    setRecipientPhone(person.phone)
    setRecipientName(person.name)
  }

  const resetForNew = () => {
    setReceipt(null)
    setAmount('')
    setNote('')
    setError(null)
    idempotencyKey.current = makeKey()
  }

  const submit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    setError(null)

    if (!selectedWallet) {
      setError({ title: 'Chưa có tài khoản thanh toán.', message: 'Cần một tài khoản thanh toán để chuyển tiền.', reasons: [] })
      return
    }
    if (!/^(0[0-9]{9}|\+84[0-9]{9})$/.test(recipientPhone.trim())) {
      setError({ title: 'Số điện thoại chưa hợp lệ.', message: 'Nhập số di động Việt Nam, ví dụ 0901234567.', reasons: [] })
      return
    }
    if (!Number.isFinite(numericAmount) || numericAmount <= 0) {
      setError({ title: 'Số tiền chưa hợp lệ.', message: 'Nhập số tiền lớn hơn 0.', reasons: [] })
      return
    }
    if (numericAmount > Number(selectedWallet.balance)) {
      setError({ title: 'Số dư không đủ.', message: `Số dư khả dụng là ${formatVnd(selectedWallet.balance)}.`, reasons: [] })
      return
    }

    setSubmitting(true)
    try {
      const result = await api.transfer(
        {
          recipientPhone: recipientPhone.trim(),
          amount: numericAmount,
          note: note.trim() || undefined,
        },
        idempotencyKey.current,
      )
      setReceipt(result)
      setAmount('')
      setNote('')
      idempotencyKey.current = makeKey()
      const walletData = await api.wallets()
      setWallets(walletData.items)
    } catch (err) {
      if (isAuthError(err)) {
        clearSession()
        router.replace('/login')
        return
      }
      const code =
        err && typeof err === 'object' && 'code' in err ? String((err as { code?: string }).code) : undefined
      const properties =
        err && typeof err === 'object' && 'properties' in err
          ? ((err as { properties?: Record<string, unknown> }).properties ?? {})
          : {}
      const rawReasons = Array.isArray(properties.reasons)
        ? properties.reasons.filter((value): value is string => typeof value === 'string')
        : []
      const messages = rawReasons.map((reason) => reasonLabels[reason] ?? reason)
      setError({
        title: errorTitle(code),
        message:
          err instanceof Error && !messages.length
            ? err.message
            : messages.join(' '),
        reasons: messages,
      })
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <>
      <PageHeader
        title="Chuyển tiền"
        description="Chuyển khoản nội bộ NOVA BANK bằng số điện thoại người nhận."
        actions={
          <Link href="/beneficiaries" className="btn btn--quiet">
            Người thụ hưởng
            <ArrowRight size={15} aria-hidden />
          </Link>
        }
      />

      {receipt ? (
        <section className="sheet transfer-receipt" aria-labelledby="transfer-success-title">
          <div className="transfer-receipt__icon">
            <CheckCircle size={26} aria-hidden />
          </div>
          <p className="transfer-receipt__eyebrow">Giao dịch hoàn tất</p>
          <h2 id="transfer-success-title" className="transfer-receipt__title">
            {formatVnd(receipt.amount)}
          </h2>
          <p className="transfer-receipt__text">
            Đã chuyển đến <strong>{receipt.counterparty.name}</strong>, {receipt.counterparty.phone}.
          </p>
          <dl className="detail-list detail-list--compact">
            <div className="detail-row">
              <dt>Mã tham chiếu</dt>
              <dd>{receipt.reference}</dd>
            </div>
            <div className="detail-row">
              <dt>Nội dung</dt>
              <dd>{receipt.note || 'Chuyển khoản'}</dd>
            </div>
            <div className="detail-row">
              <dt>Trạng thái</dt>
              <dd>Thành công</dd>
            </div>
          </dl>
          <div className="transfer-receipt__actions">
            <Link
              href={receipt.transactionId ? `/transactions/${receipt.transactionId}` : '/transactions'}
              className="btn btn--primary"
            >
              Xem chi tiết
            </Link>
            <button type="button" className="btn btn--quiet" onClick={resetForNew}>
              Chuyển khoản mới
            </button>
            <Link href="/dashboard" className="btn btn--text">
              Về tổng quan
            </Link>
          </div>
        </section>
      ) : (
        <div className="dashboard-grid transfer-grid">
          <div className="col-7">
            <section className="sheet" aria-labelledby="transfer-form-title">
              <div className="sheet__head">
                <h2 id="transfer-form-title" className="sheet__title">
                  Thông tin chuyển tiền
                </h2>
                <Badge>{selectedWallet ? maskAccountId(selectedWallet.id) : loading ? 'Đang tải' : 'Chưa có tài khoản'}</Badge>
              </div>
              <form className="sheet__body transfer-form" onSubmit={submit} noValidate>
                <div className="form-row">
                  <label className="field-label" htmlFor="from-wallet">Từ tài khoản</label>
                  <select
                    id="from-wallet"
                    className="field field--select"
                    value={selectedWallet?.id ?? ''}
                    onChange={(event) => setFromWalletId(event.target.value)}
                    disabled={loading || paymentWallets.length < 1}
                  >
                    {paymentWallets.map((wallet) => (
                      <option key={wallet.id} value={wallet.id}>
                        {wallet.name} ({maskAccountId(wallet.id)})
                      </option>
                    ))}
                  </select>
                  <p className="field-help">
                    {selectedWallet
                      ? showBalance
                        ? `Số dư khả dụng ${formatVnd(selectedWallet.balance)}`
                        : 'Số dư khả dụng đang được ẩn'
                      : 'Chưa có tài khoản thanh toán.'}
                  </p>
                </div>

                <div className="form-row">
                  <label className="field-label" htmlFor="recipient-phone">Số điện thoại người nhận</label>
                  <input
                    id="recipient-phone"
                    className="field"
                    inputMode="tel"
                    autoComplete="tel"
                    placeholder="0901234567"
                    value={recipientPhone}
                    onChange={(event) => {
                      setRecipientPhone(event.target.value)
                      setRecipientName('')
                    }}
                    required
                    aria-invalid={Boolean(recipientPhone) && !/^(0[0-9]{9}|\+84[0-9]{9})$/.test(recipientPhone.trim())}
                  />
                  {recipientName && <p className="field-help">Người nhận: {recipientName}</p>}
                </div>

                {recentPeople.length > 0 && (
                  <div className="recent-people">
                    <p className="field-label">Chuyển gần đây</p>
                    <div className="recent-people__list">
                      {recentPeople.map((person) => (
                        <button
                          type="button"
                          key={person.phone}
                          className="person-chip"
                          onClick={() => choosePerson(person)}
                        >
                          {person.name}
                        </button>
                      ))}
                    </div>
                  </div>
                )}

                <div className="form-row">
                  <label className="field-label" htmlFor="transfer-amount">Số tiền</label>
                  <div className="amount-field">
                    <input
                      id="transfer-amount"
                      className="field"
                      inputMode="decimal"
                      type="number"
                      min="0.01"
                      step="1000"
                      placeholder="0"
                      value={amount}
                      onChange={(event) => setAmount(event.target.value)}
                      required
                    />
                    <span aria-hidden>₫</span>
                  </div>
                </div>

                <TextField
                  id="transfer-note"
                  label="Nội dung"
                  className="workspace-text-field"
                  size="lg"
                  maxLength={255}
                  placeholder="Ví dụ: Tiền ăn tháng 11"
                  value={note}
                  onChange={(event) => setNote(event.target.value)}
                />

                <p className="form-note">
                  Giao dịch trên 50.000.000 ₫ có thể được kiểm tra thêm. Tiền được ghi có ngay sau khi hoàn tất.
                </p>

                {error && (
                  <div className="form-error" role="alert">
                    <AlertCircle size={17} aria-hidden />
                    <div>
                      <p className="form-error__title">{error.title}</p>
                      {error.reasons.length > 0 ? (
                        <ul>
                          {error.reasons.map((reason) => <li key={reason}>{reason}</li>)}
                        </ul>
                      ) : (
                        <p>{error.message}</p>
                      )}
                    </div>
                  </div>
                )}

                <div className="form-actions">
                  <Button
                    type="submit"
                    size="lg"
                    className="transfer-submit"
                    disabled={!valid}
                    loading={submitting}
                    icon={<Send />}
                  >
                    {submitting ? 'Đang chuyển…' : 'Chuyển tiền'}
                  </Button>
                  <p className="form-actions__note">
                    <ShieldCheck size={14} aria-hidden />
                    Được bảo vệ bởi kiểm tra gian lận NOVA BANK.
                  </p>
                </div>
              </form>
            </section>
          </div>

          <aside className="col-5 transfer-aside">
            <Card as="section" className="transfer-summary-card" aria-labelledby="transfer-summary-title">
              <div className="sheet__head">
                <h2 id="transfer-summary-title" className="sheet__title">Bạn đang chuyển</h2>
                <Badge tone="info">Xem trước</Badge>
              </div>
              <div className="sheet__body transfer-summary">
                <div className="transfer-showcase">
                  <div className="transfer-showcase__art"><NovaScene mode="transfer" /></div>
                  <div className="transfer-showcase__copy">
                    <p className="transfer-summary__amount">
                      {numericAmount > 0 ? formatVnd(numericAmount) : '0 ₫'}
                    </p>
                    <p className="transfer-summary__recipient">
                      {recipientPhone ? `Đến ${recipientName || recipientPhone}` : 'Chưa chọn người nhận'}
                    </p>
                  </div>
                </div>
                <dl className="detail-list detail-list--compact">
                  <div className="detail-row">
                    <dt>Từ tài khoản</dt>
                    <dd>{selectedWallet ? maskAccountId(selectedWallet.id) : '—'}</dd>
                  </div>
                  <div className="detail-row">
                    <dt>Phí giao dịch</dt>
                    <dd>Miễn phí</dd>
                  </div>
                  <div className="detail-row">
                    <dt>Số dư còn lại</dt>
                    <dd>
                      {!showBalance
                        ? '••••••'
                        : selectedWallet && numericAmount > 0
                          ? formatVnd(Math.max(0, Number(selectedWallet.balance) - numericAmount))
                          : formatVnd(selectedWallet?.balance ?? 0)}
                    </dd>
                  </div>
                </dl>
              </div>
            </Card>

            <section className="note">
              <ShieldCheck size={16} aria-hidden />
              <div>
                <h2 className="note__title">Trước khi chuyển</h2>
                <p className="note__text">
                  Kiểm tra kỹ số điện thoại và tên người nhận. Giao dịch đã hoàn tất không thể hoàn tác.
                </p>
              </div>
            </section>
          </aside>
        </div>
      )}
    </>
  )
}
