'use client'

import { useCallback, useEffect, useMemo, useState } from 'react'
import Link from 'next/link'
import { useRouter } from 'next/navigation'
import { AlertCircle, Bell, CheckCheck, Shield } from 'lucide-react'
import PageHeader from '@/components/app/page-header'
import { useSession } from '@/components/app/session'
import { api, clearSession, type TransactionItem } from '@/lib/api'
import { errorMessage, isAuthError } from '@/lib/errors'
import { formatDateTime, formatVnd } from '@/lib/format'

const READ_KEY = 'nova.notifications.read'

type Filter = 'all' | 'transactions' | 'security'

interface NotificationItem {
  id: string
  kind: 'transaction' | 'security'
  title: string
  text: string
  at?: string
  href?: string
  amount?: number
  incoming?: boolean
}

function readNotificationIds(): string[] {
  if (typeof window === 'undefined') return []
  try {
    const raw = window.localStorage.getItem(READ_KEY)
    const parsed = raw ? JSON.parse(raw) : []
    return Array.isArray(parsed) ? parsed : []
  } catch {
    return []
  }
}

export default function NotificationsPage() {
  const router = useRouter()
  const { profile } = useSession()
  const [transfers, setTransfers] = useState<TransactionItem[] | undefined>()
  const [readIds, setReadIds] = useState<string[]>([])
  const [filter, setFilter] = useState<Filter>('all')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const load = useCallback(async () => {
    setLoading(true)
    setError('')
    setReadIds(readNotificationIds())
    try {
      const response = await api.transactions({ limit: 20 })
      setTransfers(response.items)
    } catch (err) {
      if (isAuthError(err)) {
        clearSession()
        router.replace('/login')
        return
      }
      setError(errorMessage(err, 'Không thể tải thông báo.'))
    } finally {
      setLoading(false)
    }
  }, [router])

  useEffect(() => {
    load()
  }, [load])

  const items = useMemo<NotificationItem[]>(() => {
    const transactionItems = (transfers ?? []).map((transfer) => {
      const incoming = transfer.direction === 'INCOMING'
      return {
        id: `transfer:${transfer.id}`,
        kind: 'transaction' as const,
        title: transfer.description,
        text: transfer.note || 'Giao dịch chuyển khoản',
        at: transfer.completedAt,
        href: `/transactions/${transfer.id}`,
        amount: Number(transfer.amount),
        incoming,
      }
    })
    const securityItems: NotificationItem[] = profile
      ? [
          {
            id: 'security:current',
            kind: 'security',
            title: 'Phiên đăng nhập hiện tại',
            text: `${profile.phone}, hạng ${profile.tier}.`,
            href: '/security',
          },
        ]
      : []
    return [...transactionItems, ...securityItems].sort((a, b) => {
      if (!a.at) return 1
      if (!b.at) return -1
      return new Date(b.at).getTime() - new Date(a.at).getTime()
    })
  }, [transfers, profile])

  const visible = items.filter((item) => filter === 'all' || item.kind === filter)
  const unread = items.filter((item) => !readIds.includes(item.id)).length

  const markRead = (id: string) => {
    if (readIds.includes(id)) return
    const next = [...readIds, id]
    setReadIds(next)
    window.localStorage.setItem(READ_KEY, JSON.stringify(next))
  }

  const markAllRead = () => {
    const next = Array.from(new Set([...readIds, ...items.map((item) => item.id)]))
    setReadIds(next)
    window.localStorage.setItem(READ_KEY, JSON.stringify(next))
  }

  return (
    <>
      <PageHeader
        title="Thông báo"
        description={unread > 0 ? `${unread} thông báo chưa đọc.` : 'Bạn đã xem hết thông báo.'}
        actions={
          <button type="button" className="btn btn--quiet" onClick={markAllRead} disabled={unread === 0}>
            <CheckCheck size={15} aria-hidden />
            Đánh dấu tất cả đã đọc
          </button>
        }
      />

      {error && (
        <div className="dashboard-alert" role="alert">
          <span className="dashboard-alert__icon">
            <AlertCircle size={18} aria-hidden />
          </span>
          <div>
            <p className="dashboard-alert__title">Không tải được thông báo.</p>
            <p>{error}</p>
          </div>
          <button type="button" className="btn btn--quiet" onClick={load}>Thử lại</button>
        </div>
      )}

      <div className="filter-bar">
        <div className="tabs" role="group" aria-label="Lọc thông báo">
          {(
            [
              ['all', 'Tất cả'],
              ['transactions', 'Giao dịch'],
              ['security', 'Bảo mật'],
            ] as const
          ).map(([value, label]) => (
            <button
              key={value}
              type="button"
              className="tab"
              aria-pressed={filter === value}
              onClick={() => setFilter(value)}
            >
              {label}
            </button>
          ))}
        </div>
      </div>

      {loading ? (
        <div className="notification-list" aria-busy="true" aria-label="Đang tải thông báo">
          {[0, 1, 2].map((item) => (
            <div className="sheet notification" key={item}>
              <span className="skeleton skeleton--pulse skeleton--line" />
              <span className="skeleton skeleton--pulse skeleton--row" />
            </div>
          ))}
        </div>
      ) : visible.length === 0 ? (
        <section className="sheet">
          <div className="empty-row">
            <Bell size={20} aria-hidden />
            <p className="empty-row__title">Không có thông báo.</p>
            <p>Thông báo giao dịch và bảo mật sẽ xuất hiện ở đây.</p>
          </div>
        </section>
      ) : (
        <div className="notification-list">
          {visible.map((item) => {
            const isRead = readIds.includes(item.id)
            return (
              <Link
                key={item.id}
                href={item.href ?? '/notifications'}
                className={`sheet notification${isRead ? '' : ' notification--unread'}`}
                onClick={() => markRead(item.id)}
              >
                <span className="notification__icon" aria-hidden>
                  {item.kind === 'security' ? <Shield size={17} /> : <Bell size={17} />}
                </span>
                <span className="notification__body">
                  <span className="notification__head">
                    <span className="notification__title">{item.title}</span>
                    {!isRead && (
                      <>
                        <span className="notification__dot" aria-hidden />
                        <span className="visually-hidden">Chưa đọc</span>
                      </>
                    )}
                  </span>
                  <span className="notification__text">{item.text}</span>
                  {item.at && <span className="notification__meta">{formatDateTime(item.at)}</span>}
                </span>
                {item.amount !== undefined && (
                  <span className={item.incoming ? 'notification__amount amount--in' : 'notification__amount amount--out'}>
                    {item.incoming ? '+' : '-'}
                    {formatVnd(item.amount)}
                  </span>
                )}
              </Link>
            )
          })}
        </div>
      )}
    </>
  )
}
