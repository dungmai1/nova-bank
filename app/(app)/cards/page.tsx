'use client'

import Link from 'next/link'
import { CreditCard, Phone } from 'lucide-react'
import PageHeader from '@/components/app/page-header'

export default function CardsPage() {
  return (
    <>
      <PageHeader
        title="Thẻ"
        description="Quản lý thẻ ghi nợ và thẻ tín dụng của bạn."
      />

      <section className="sheet">
        <div className="empty-row empty-row--roomy">
          <CreditCard size={22} aria-hidden />
          <p className="empty-row__title">Chưa có thẻ trên tài khoản này.</p>
          <p>
            NOVA BANK chưa phát hành thẻ cho hồ sơ hiện tại. Hotline hỗ trợ mở thẻ từ 07:00 đến 22:00 mỗi ngày.
          </p>
          <div className="empty-row__actions">
            <a href="tel:19008888" className="btn btn--primary">
              <Phone size={15} aria-hidden />
              Gọi 1900 8888
            </a>
            <Link href="/accounts" className="btn btn--quiet">
              Xem tài khoản
            </Link>
          </div>
        </div>
      </section>

      <div className="info-grid">
        <section className="note">
          <CreditCard size={16} aria-hidden />
          <div>
            <h2 className="note__title">Thẻ ghi nợ</h2>
            <p className="note__text">Thanh toán trực tiếp bằng số dư tài khoản thanh toán.</p>
          </div>
        </section>
        <section className="note">
          <Phone size={16} aria-hidden />
          <div>
            <h2 className="note__title">Cần hỗ trợ?</h2>
            <p className="note__text">
              Gọi <a href="tel:19008888">1900 8888</a> để được tư vấn mở thẻ.
            </p>
          </div>
        </section>
      </div>
    </>
  )
}
