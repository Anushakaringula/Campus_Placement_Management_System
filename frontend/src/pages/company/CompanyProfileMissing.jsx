import { Building2 } from 'lucide-react'
import Card from '../../components/Card'
import EmptyState from '../../components/EmptyState'

/** Only possible when a COMPANY login was made directly in the database. */
export default function CompanyProfileMissing() {
  return (
    <Card>
      <EmptyState
        icon={Building2}
        title="No company is linked to this account"
        description="Ask the placement office to create a company account for you. You need one to post jobs."
      />
    </Card>
  )
}
