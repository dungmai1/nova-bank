import Link from 'next/link'
import { ArrowUpRight, Download, History, Send, Users } from 'lucide-react'
import { Card, CardHeader } from '@/components/ui/affect/card-clean'

const actions = [
  { label: 'Chuyển tiền', href: '/transfers', icon: Send, primary: true },
  { label: 'Người thụ hưởng', href: '/beneficiaries', icon: Users },
  { label: 'Xem giao dịch', href: '/transactions', icon: History },
  { label: 'Tải sao kê', href: '/statements', icon: Download },
]

export default function QuickActions() {
  return (
    <Card as="section" className="quick-card" aria-labelledby="actions-title">
      <CardHeader titleAs="h2" title={<span id="actions-title">Thao tác nhanh</span>} />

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
    </Card>
  )
}
