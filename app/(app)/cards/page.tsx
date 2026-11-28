import Image from 'next/image'
import Link from 'next/link'
import { ArrowUpRight, CreditCard, Phone } from 'lucide-react'
import PageHeader from '@/components/app/page-header'
import { Badge } from '@/components/ui/affect/badge-clean'
import { Card, CardContent, CardHeader } from '@/components/ui/affect/card-clean'
import { EmptyState } from '@/components/ui/affect/empty-state-clean'

export default function CardsPage() {
  return (
    <>
      <PageHeader title="Thẻ" description="Quản lý thẻ ghi nợ và thẻ tín dụng của bạn." />

      <Card as="section" className="card-showcase" aria-labelledby="card-showcase-title">
        <div className="card-showcase__copy">
          <Badge tone="neutral" dot>Chưa phát hành</Badge>
          <EmptyState
            bare
            icon={null}
            title={<strong id="card-showcase-title">Chưa có thẻ trên tài khoản này.</strong>}
            text="Bạn có thể gọi hotline để được tư vấn mở thẻ hoặc tiếp tục sử dụng tài khoản thanh toán."
            action={(
              <>
                <a href="tel:19008888" className="btn btn--primary">
                  <Phone size={15} aria-hidden /> Gọi 1900 8888
                </a>
                <Link href="/accounts" className="btn btn--quiet">
                  Xem tài khoản <ArrowUpRight size={15} aria-hidden />
                </Link>
              </>
            )}
          />
        </div>
        <figure className="card-showcase__art">
          <Image
            src="/nova/cards-illustration.webp"
            alt=""
            fill
            sizes="(max-width: 656px) 100vw, (max-width: 1200px) 50vw, 640px"
            className="card-showcase__image"
          />
          <figcaption className="card-showcase__caption">Hình minh họa thẻ</figcaption>
        </figure>
      </Card>

      <div className="info-grid">
        <Card as="section">
          <CardHeader titleAs="h2" title="Thẻ ghi nợ" icon={<CreditCard aria-hidden />} />
          <CardContent>Thanh toán trực tiếp bằng số dư tài khoản thanh toán.</CardContent>
        </Card>
        <Card as="section">
          <CardHeader titleAs="h2" title="Hỗ trợ mở thẻ" icon={<Phone aria-hidden />} />
          <CardContent>Hotline <a href="tel:19008888" className="workspace-inline-link">1900 8888</a> hoạt động từ 07:00 đến 22:00 mỗi ngày.</CardContent>
        </Card>
      </div>
    </>
  )
}
