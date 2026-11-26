'use client'

import { useEffect, useState } from 'react'
import Link from 'next/link'
import { Trash2, ShieldCheck } from 'lucide-react'
import PageHeader from '@/components/app/page-header'
import { isPersistentSession } from '@/lib/api'
import { formatDateTime } from '@/lib/format'
import { clearLoginHistory, getLoginHistory, type LoginEvent } from '@/lib/local-history'

export default function LoginHistoryPage() {
  const [history, setHistory] = useState<LoginEvent[]>([])
  const [persistent, setPersistent] = useState(false)

  useEffect(() => {
    setHistory(getLoginHistory())
    setPersistent(isPersistentSession())
  }, [])

  const clear = () => {
    clearLoginHistory()
    setHistory([])
  }

  return (
    <>
      <PageHeader
        title="Lịch sử đăng nhập"
        description="Các lần đăng nhập được ghi nhận trên thiết bị này."
        actions={
          <Link href="/security" className="btn btn--quiet">
            <ShieldCheck size={15} aria-hidden />
            Bảo mật
          </Link>
        }
      />

      <section className="sheet session-current" aria-labelledby="current-session-title">
        <div className="sheet__head">
          <h2 id="current-session-title" className="sheet__title">Phiên hiện tại</h2>
          <span className="chip chip--ok">Đang hoạt động</span>
        </div>
        <div className="sheet__body">
          <p className="session-current__title">Trình duyệt này</p>
          <p className="session-current__text">
            {persistent
              ? 'Phiên được ghi nhớ trên thiết bị cho đến khi bạn đăng xuất.'
              : 'Phiên chỉ tồn tại trong tab trình duyệt này.'}
          </p>
        </div>
      </section>

      <div className="section-head">
        <h2 className="sheet__title">Các lần đăng nhập</h2>
        {history.length > 0 && (
          <button type="button" className="btn btn--text" onClick={clear}>
            <Trash2 size={14} aria-hidden />
            Xóa lịch sử trên thiết bị
          </button>
        )}
      </div>

      {history.length === 0 ? (
        <section className="sheet">
          <div className="empty-row">
            <ShieldCheck size={20} aria-hidden />
            <p className="empty-row__title">Chưa có lịch sử trên thiết bị này.</p>
            <p>Lần đăng nhập tiếp theo sẽ được ghi nhận tại đây. Lịch sử này không được lưu trên máy chủ.</p>
          </div>
        </section>
      ) : (
        <ol className="timeline">
          {history.map((event, index) => (
            <li className="sheet timeline__item" key={event.id}>
              <span className={`timeline__dot${index === 0 ? ' timeline__dot--current' : ''}`} aria-hidden />
              <div>
                <p className="timeline__title">
                  {index === 0 ? 'Lần đăng nhập gần nhất' : 'Đăng nhập'}
                  <span className="chip chip--neutral">{event.mode === 'persistent' ? 'Ghi nhớ' : 'Phiên tạm'}</span>
                </p>
                <p className="timeline__text">{event.device}, {event.browser}</p>
                <p className="timeline__meta">{formatDateTime(event.at)}</p>
              </div>
            </li>
          ))}
        </ol>
      )}
    </>
  )
}
