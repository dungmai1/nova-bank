import Link from 'next/link'
import { Landmark } from 'lucide-react'

export default function Brand({ href, className = '', onClick }: {
  href: string
  className?: string
  onClick?: () => void
}) {
  return (
    <Link href={href} className={`brand ${className}`} onClick={onClick}>
      <span className="brand__mark" aria-hidden><Landmark size={17} /></span>
      <span className="brand__text">
        <span className="brand__name">Nova Bank</span>
        <span className="brand__sub">Ngân hàng số</span>
      </span>
    </Link>
  )
}
