'use client'

import { useCallback, useEffect, useMemo, useState } from 'react'
import Link from 'next/link'
import { useRouter } from 'next/navigation'
import { AlertCircle, Bell, CheckCheck, Shield } from 'lucide-react'
import PageHeader from '@/components/app/page-header'
import { api, clearSession, type NotificationItem } from '@/lib/api'
import { errorMessage, isAuthError } from '@/lib/errors'
import { formatDateTime, formatVnd } from '@/lib/format'

type Filter = 'all' | 'TRANSACTION' | 'SECURITY'

export default function NotificationsPage() {
  const router = useRouter()
  const [items, setItems] = useState<NotificationItem[]>([])
  const [unread, setUnread] = useState(0)
  const [filter, setFilter] = useState<Filter>('all')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const load = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const response = await api.notifications()
      setItems(response.items)
      setUnread(response.unreadCount)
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

  const visible = useMemo(
    () => items.filter((item) => filter === 'all' || item.kind === filter),
    [items, filter],
  )

  const markRead = async (item: NotificationItem) => {
    if (item.readAt) return
    const readAt = new Date().toISOString()
    setItems((current) =>
      current.map((entry) => (entry.id === item.id ? { ...entry, readAt } : entry)),
    )
    setUnread((current) => Math.max(0, current - 1))
    try {
      await api.markNotificationRead(item.id)
    } catch (err) {
      if (isAuthError(err)) {
        clearSession()
        router.replace('/login')
        return
      }
      await load()
    }
  }

  const markAllRead = async () => {
    if (unread === 0) return
    const readAt = new Date().toISOString()
    setItems((current) =>
      current.map((entry) => (entry.readAt ? entry : { ...entry, readAt })),
    )
    setUnread(0)
    try {
      await api.markAllNotificationsRead()
    } catch (err) {
      if (isAuthError(err)) {
        clearSession()
        router.replace('/login')
        return
      }
      await load()
    }
  }

  return (
    <>
      <PageHeader
        title="Thông báo"
        description={unread > 0 ? `${unread} thông báo chưa đọc.` : 'Bạn đã xem hết thông báo.'}
        actions={
          <button
            type="button"
            className="btn btn--quiet"
            onClick={() => void markAllRead()}
            disabled={unread === 0}
          >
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
              ['TRANSACTION', 'Giao dịch'],
              ['SECURITY', 'Bảo mật'],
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
            const isRead = Boolean(item.readAt)
            const incoming = item.direction === 'INCOMING'
            const href =
              item.kind === 'SECURITY'
                ? '/security'
                : item.transactionId
                  ? `/transactions/${item.transactionId}`
                  : '/transactions'
            return (
              <Link
                key={item.id}
                href={href}
                className={`sheet notification${isRead ? '' : ' notification--unread'}`}
                onClick={() => void markRead(item)}
              >
                <span className="notification__icon" aria-hidden>
                  {item.kind === 'SECURITY' ? <Shield size={17} /> : <Bell size={17} />}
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
                  <span className="notification__text">{item.body}</span>
                  <span className="notification__meta">{formatDateTime(item.createdAt)}</span>
                </span>
                {item.amount !== null && (
                  <span className={incoming ? 'notification__amount amount--in' : 'notification__amount amount--out'}>
                    {incoming ? '+' : '-'}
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
