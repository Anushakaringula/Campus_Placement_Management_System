import { JOB_STATUSES } from '../utils/jobs'
import SelectFilter from './SelectFilter'

const OPTIONS = Object.entries(JOB_STATUSES).map(([key, { label }]) => [key, label])

export default function JobStatusFilter(props) {
  return <SelectFilter label="Filter by status" allLabel="All statuses" options={OPTIONS} {...props} />
}
