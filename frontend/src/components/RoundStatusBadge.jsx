import { ROUND_STATUSES } from '../utils/rounds'
import Badge from './Badge'

export default function RoundStatusBadge({ status }) {
  const { label, tone } = ROUND_STATUSES[status]
  return <Badge tone={tone}>{label}</Badge>
}
