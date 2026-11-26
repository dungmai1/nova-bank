import Link from 'next/link'
import { ArrowUpRight, Download, History, Send, Users, Zap } from 'lucide-react'

const actions = [
  { label: 'Chuyển tiền', href: '/transfers', icon: Send, primary: true },
  { label: 'Người thụ hưởng', href: '/beneficiaries', icon: Users },
  { label: 'Xem giao dịch', href: '/transactions', icon: History },
  { label: 'Tải sao kê', href: '/statements', icon: Download },
]

export default function QuickActions() {
  return (
    <section className="sheet quick-card" aria-labelledby="actions-title">
      <div className="sheet__head">
        <div>
          <h2 id="actions-title" className="sheet__title">
            Thao tác nhanh
          </h2>
          <p className="sheet__sub">Bốn việc thường dùng nhất</p>
        </div>
        <Zap size={18} aria-hidden className="sheet__head-icon" />
      </div>

      <div className="quick-grid">
        {actions.map((action) => {
          const Icon = action.icon
          return (
            <Link
              key={action.label}
              href={action.href}
              className={`quick-tile${action.primary ? ' quick-tile--primary' : ''}`}
            >
              <span className="quick-tile__icon">
                <Icon size={18} aria-hidden />
              </span>
              <span className="quick-tile__label">{action.label}</span>
              <ArrowUpRight size={15} aria-hidden className="quick-tile__arrow" />
            </Link>
          )
        })}
      </div>
    </section>
  )
}
