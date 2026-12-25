import { INTERVIEW_STATUSES } from '../utils/interviews'
import Badge from './Badge'

export default function InterviewStatusBadge({ status }) {
  const { label, tone } = INTERVIEW_STATUSES[status]
  return <Badge tone={tone}>{label}</Badge>
}
