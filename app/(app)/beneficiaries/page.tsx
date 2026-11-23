'use client'

import { useCallback, useEffect, useMemo, useState } from 'react'
import Link from 'next/link'
import { useRouter } from 'next/navigation'
import { AlertCircle, ArrowRight, Search, Send, Users } from 'lucide-react'
import PageHeader from '@/components/app/page-header'
import { api, clearSession, type TransactionItem } from '@/lib/api'
import { errorMessage, isAuthError } from '@/lib/errors'
import { formatDate } from '@/lib/format'

interface Beneficiary {
  userId: string
  name: string
  phone: string
  lastAt: string
  count: number
}

const initials = (name: string) =>
  name
    .trim()
    .split(/\s+/)
    .slice(-2)
    .map((part) => part[0])
    .join('')
    .toUpperCase()

export default function BeneficiariesPage() {
  const router = useRouter()
  const [transfers, setTransfers] = useState<TransactionItem[] | undefined>()
  const [query, setQuery] = useState('')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const load = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const response = await api.transactions({ limit: 100 })
      setTransfers(response.items)
    } catch (err) {
      if (isAuthError(err)) {
        clearSession()
        router.replace('/login')
        return
      }
      setError(errorMessage(err, 'Không thể tải danh sách người thụ hưởng.'))
    } finally {
      setLoading(false)
    }
  }, [router])

  useEffect(() => {
    load()
  }, [load])

  const beneficiaries = useMemo(() => {
    const map = new Map<string, Beneficiary>()
    for (const transfer of transfers ?? []) {
      if (transfer.direction !== 'OUTGOING' || transfer.type !== 'TRANSFER') continue
      const key = transfer.counterparty.phone || transfer.counterparty.userId
      if (!key) continue
      const current = map.get(key)
      if (!current) {
        map.set(key, {
          userId: transfer.counterparty.userId ?? key,
          name: transfer.counterparty.name,
          phone: transfer.counterparty.phone,
          lastAt: transfer.completedAt,
          count: 1,
        })
      } else {
        current.count += 1
        if (new Date(transfer.completedAt) > new Date(current.lastAt)) {
          current.lastAt = transfer.completedAt
        }
      }
    }
    return Array.from(map.values()).sort(
      (a, b) => new Date(b.lastAt).getTime() - new Date(a.lastAt).getTime(),
    )
  }, [transfers])

  const visible = beneficiaries.filter((beneficiary) => {
    const value = query.trim().toLowerCase()
    if (!value) return true
    return (
      beneficiary.name.toLowerCase().includes(value) ||
      beneficiary.phone.toLowerCase().includes(value)
    )
  })

  return (
    <>
      <PageHeader
        title="Người thụ hưởng"
        description="Danh bạ được tổng hợp từ những người bạn đã chuyển tiền."
        actions={
          <Link href="/transfers" className="btn btn--primary">
            <Send size={15} aria-hidden />
            Chuyển tiền
          </Link>
        }
      />

      {error && (
        <div className="dashboard-alert" role="alert">
          <span className="dashboard-alert__icon">
            <AlertCircle size={18} aria-hidden />
          </span>
          <div>
            <p className="dashboard-alert__title">Không tải được người thụ hưởng.</p>
            <p>{error}</p>
          </div>
          <button type="button" className="btn btn--quiet" onClick={load}>
            Thử lại
          </button>
        </div>
      )}

      <div className="filter-bar">
        <label className="filter-search">
          <Search size={16} aria-hidden />
          <span className="visually-hidden">Tìm người thụ hưởng</span>
          <input
            type="search"
            className="field"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder="Tìm theo tên hoặc số điện thoại"
          />
        </label>
        {!loading && (
          <p className="filter-count">
            {visible.length} người thụ hưởng
          </p>
        )}
      </div>

      {loading ? (
        <div className="beneficiary-grid" aria-busy="true" aria-label="Đang tải người thụ hưởng">
          {[0, 1, 2].map((item) => (
            <div className="sheet beneficiary" key={item}>
              <span className="skeleton skeleton--pulse skeleton--line" />
              <span className="skeleton skeleton--pulse skeleton--row" />
            </div>
          ))}
        </div>
      ) : visible.length === 0 ? (
        <section className="sheet">
          <div className="empty-row">
            <Users size={20} aria-hidden />
            <p className="empty-row__title">
              {beneficiaries.length === 0 ? 'Chưa có người thụ hưởng.' : 'Không tìm thấy người phù hợp.'}
            </p>
            <p>
              {beneficiaries.length === 0
                ? 'Người thụ hưởng sẽ xuất hiện sau giao dịch chuyển tiền đầu tiên.'
                : 'Thử một tên hoặc số điện thoại khác.'}
            </p>
            {beneficiaries.length === 0 && (
              <Link href="/transfers" className="btn btn--quiet">Chuyển tiền</Link>
            )}
          </div>
        </section>
      ) : (
        <div className="beneficiary-grid">
          {visible.map((beneficiary) => (
            <article className="sheet beneficiary" key={beneficiary.phone || beneficiary.userId}>
              <div className="beneficiary__head">
                <span className="beneficiary__avatar" aria-hidden>
                  {initials(beneficiary.name)}
                </span>
                <div>
                  <h2 className="beneficiary__name">{beneficiary.name}</h2>
                  <p className="beneficiary__phone">{beneficiary.phone}</p>
                </div>
              </div>

              <p className="beneficiary__meta">
                {beneficiary.count} giao dịch. Lần cuối {formatDate(beneficiary.lastAt)}.
              </p>

              <div className="beneficiary__actions">
                <Link
                  href={`/transfers?to=${encodeURIComponent(beneficiary.phone)}&name=${encodeURIComponent(beneficiary.name)}`}
                  className="btn btn--quiet btn--block"
                >
                  <Send size={15} aria-hidden />
                  Chuyển tiền
                </Link>
                <Link
                  href={`/transactions?q=${encodeURIComponent(beneficiary.phone)}`}
                  className="btn btn--text"
                >
                  Xem giao dịch
                  <ArrowRight size={14} aria-hidden />
                </Link>
              </div>
            </article>
          ))}
        </div>
      )}
    </>
  )
}
