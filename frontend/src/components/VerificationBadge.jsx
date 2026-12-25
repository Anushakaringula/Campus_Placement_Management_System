import { VERIFICATION_STATUSES } from '../utils/verification'
import Badge from './Badge'

export default function VerificationBadge({ status }) {
  const { label, tone } = VERIFICATION_STATUSES[status]
  return <Badge tone={tone}>{label}</Badge>
}
