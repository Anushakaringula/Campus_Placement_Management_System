import Badge from '../../components/Badge'

export default function EligibilityBadge({ eligibility }) {
  const { eligible, profileComplete, profileVerified, placed, reasons } = eligibility
  if (eligible) return <Badge tone="success">Eligible</Badge>
  if (placed) return <Badge tone="info">Already placed</Badge>
  if (!profileComplete) return <Badge tone="warning">Profile needed</Badge>
  // Verification is the only thing missing.
  if (!profileVerified && reasons.length === 1) return <Badge tone="warning">Verification needed</Badge>
  return <Badge>Not eligible</Badge>
}
