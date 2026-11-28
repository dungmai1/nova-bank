import { Card } from '@/components/ui/affect/card-clean'
import { EmptyState, type EmptyStateProps } from '@/components/ui/affect/empty-state-clean'

export default function EmptyPanel(props: EmptyStateProps) {
  return (
    <Card as="section" className="empty-card">
      <EmptyState {...props} />
    </Card>
  )
}
