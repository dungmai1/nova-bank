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
      <div>
        <h1 className="dashboard-title">{title}</h1>
        {description && <p className="dashboard-sub">{description}</p>}
      </div>
      {meta ?? actions}
    </header>
  )
}
