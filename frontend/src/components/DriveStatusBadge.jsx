import { DRIVE_STATUSES } from '../utils/drives'
import Badge from './Badge'

export default function DriveStatusBadge({ status }) {
  const { label, tone } = DRIVE_STATUSES[status]
  return <Badge tone={tone}>{label}</Badge>
}
