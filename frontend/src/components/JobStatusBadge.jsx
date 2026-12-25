import { JOB_STATUSES, displayStatus } from '../utils/jobs'
import Badge from './Badge'

export default function JobStatusBadge({ job }) {
  const { label, tone } = JOB_STATUSES[displayStatus(job)]
  return <Badge tone={tone}>{label}</Badge>
}
