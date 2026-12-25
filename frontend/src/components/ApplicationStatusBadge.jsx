import { APPLICATION_STATUSES } from '../utils/applications'
import Badge from './Badge'

export default function ApplicationStatusBadge({ status }) {
  const { label, tone } = APPLICATION_STATUSES[status]
  return <Badge tone={tone}>{label}</Badge>
}
