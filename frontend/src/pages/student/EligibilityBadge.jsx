import Badge from '../../components/Badge'
import { isVerificationMet } from '../../utils/eligibility'

export default function EligibilityBadge({ eligibility }) {
  const { eligible, profileComplete, placed, policyRestricted, reasons, criteria } = eligibility
  if (eligible) return <Badge tone="success">Eligible</Badge>
  if (policyRestricted) return <Badge tone="info">{placed ? 'Already placed' : 'Placement policy'}</Badge>
  if (!profileComplete) return <Badge tone="warning">Profile needed</Badge>
  // Verification is the only thing missing.
  if (!isVerificationMet(criteria) && reasons.length === 1) return <Badge tone="warning">Verification needed</Badge>
  return <Badge>Not eligible</Badge>
}
