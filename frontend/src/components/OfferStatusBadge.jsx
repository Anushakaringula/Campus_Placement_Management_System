import { OFFER_STATUSES } from '../utils/offers'
import Badge from './Badge'

export default function OfferStatusBadge({ status }) {
  const { label, tone } = OFFER_STATUSES[status]
  return <Badge tone={tone}>{label}</Badge>
}
