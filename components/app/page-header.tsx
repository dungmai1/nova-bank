import type { ReactNode } from 'react'

export default function PageHeader({
  title,
  description,
  meta,
  actions,
}: {
  title: string
  description?: string
  meta?: ReactNode
  actions?: ReactNode
}) {
  return (
    <header className="dashboard-head">
      <div className="dashboard-head__main">
        <p className="dashboard-eyebrow">Ngân hàng cá nhân</p>
        <h1 className="dashboard-title">{title}</h1>
        {description && <p className="dashboard-sub">{description}</p>}
      </div>
      {(meta || actions) && <div className="page-heading-extra">{meta}{actions}</div>}
    </header>
  )
}
