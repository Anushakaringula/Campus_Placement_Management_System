import { APPLICATION_STATUSES } from '../utils/applications'
import SelectFilter from './SelectFilter'

const OPTIONS = Object.entries(APPLICATION_STATUSES).map(([key, { label }]) => [key, label])

export default function ApplicationStatusFilter(props) {
  return <SelectFilter label="Filter by status" allLabel="All statuses" options={OPTIONS} {...props} />
}
