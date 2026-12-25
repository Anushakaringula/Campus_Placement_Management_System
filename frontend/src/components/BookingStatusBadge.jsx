import { BOOKING_STATUSES } from '../utils/bookings'
import Badge from './Badge'

export default function BookingStatusBadge({ status }) {
  const { label, tone } = BOOKING_STATUSES[status]
  return <Badge tone={tone}>{label}</Badge>
}
