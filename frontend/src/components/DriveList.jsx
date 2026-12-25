import { useState } from 'react'
import { CalendarDays, SearchX } from 'lucide-react'
import { DRIVE_MODES, DRIVE_STATUSES } from '../utils/drives'
import { formatDate, formatTimeRange } from '../utils/format'
import { matchesSearch } from '../utils/jobs'
import AsyncContent from './AsyncContent'
import DataTable from './DataTable'
import DriveStatusBadge from './DriveStatusBadge'
import EmptyState from './EmptyState'
import ListToolbar from './ListToolbar'
import SelectFilter from './SelectFilter'
import TextLink from './TextLink'

/** Searchable drive table used by all three roles. `statuses` are the ones this role can see. */
export default function DriveList({ request, basePath, emptyDescription, statuses = Object.keys(DRIVE_STATUSES) }) {
  const [query, setQuery] = useState('')
  const [status, setStatus] = useState('')

  const columns = [
    {
      heading: 'Company',
      render: (drive) => (
        <>
          <TextLink to={`${basePath}/${drive.id}`}>{drive.companyName}</TextLink>
          {drive.title && (
            <span className="block max-w-56 truncate text-xs text-slate-500" title={drive.title}>
              {drive.title}
            </span>
          )}
        </>
      ),
    },
    { heading: 'Status', render: (drive) => <DriveStatusBadge status={drive.status} /> },
    { heading: 'Drive date', render: (drive) => formatDate(drive.driveDate) },
    { heading: 'Time', render: (drive) => formatTimeRange(drive) ?? 'Not decided yet' },
    {
      heading: 'Registration deadline',
      render: (drive) => (
        <>
          {formatDate(drive.registrationDeadline)}
          {!drive.registrationOpen && <span className="ml-2 text-xs text-slate-500">Closed</span>}
        </>
      ),
    },
    { heading: 'Mode', render: (drive) => DRIVE_MODES[drive.mode] },
    {
      heading: 'Venue',
      render: (drive) =>
        drive.mode === 'ONLINE' ? (
          'Not needed'
        ) : (
          <span className="block max-w-56 truncate" title={drive.venue}>
            {drive.venue}
          </span>
        ),
    },
  ]

  return (
    <AsyncContent request={request} label="Loading placement drives">
      {(drives) => {
        const matches = drives.filter(
          (drive) => matchesSearch(drive, ['companyName', 'title', 'venue'], query) && (!status || drive.status === status),
        )
        return (
          <div className="rounded-lg border border-slate-200 bg-white shadow-xs">
            {drives.length === 0 ? (
              <EmptyState icon={CalendarDays} title="No placement drives yet" description={emptyDescription} />
            ) : (
              <>
                <ListToolbar
                  label="Search drives"
                  placeholder="Search company, title or venue"
                  query={query}
                  onQueryChange={setQuery}
                  shown={matches.length}
                  total={drives.length}
                >
                  <SelectFilter
                    label="Filter by status"
                    allLabel="All statuses"
                    options={statuses.map((key) => [key, DRIVE_STATUSES[key].label])}
                    value={status}
                    onChange={setStatus}
                  />
                </ListToolbar>
                {matches.length > 0 ? (
                  <DataTable label="Placement drives table" columns={columns} rows={matches} />
                ) : (
                  <EmptyState icon={SearchX} title="No matching drives" description="Try another search or status." />
                )}
              </>
            )}
          </div>
        )
      }}
    </AsyncContent>
  )
}
