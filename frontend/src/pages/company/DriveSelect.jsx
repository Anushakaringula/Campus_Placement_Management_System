import { getCompanyDrives } from '../../api/drives'
import SelectField from '../../components/SelectField'
import { useFetch } from '../../hooks/useFetch'
import { DRIVE_MODES, DRIVE_STATUSES, hasEnded } from '../../utils/drives'
import { formatDrivePeriod } from '../../utils/format'

const HINTS = {
  loading: 'Loading your placement drives',
  error: 'Your placement drives could not be loaded. Reload the page to choose one.',
}

const describe = (drive) =>
  `${formatDrivePeriod(drive)}, ${DRIVE_MODES[drive.mode]}${hasEnded(drive) ? ` (${DRIVE_STATUSES[drive.status].label})` : ''}`

/** Lists the drives a job can join. `current` stays listed even if it has ended, so it is never dropped silently. */
export default function DriveSelect({ current, ...props }) {
  const { status, data } = useFetch(getCompanyDrives)
  const drives = (data ?? []).filter((drive) => !hasEnded(drive) && drive.id !== current?.id)

  return (
    <SelectField
      label="Placement drive"
      optional
      placeholder="No drive (standalone job)"
      options={[...(current ? [current] : []), ...drives].map((drive) => [drive.id, describe(drive)])}
      hint={HINTS[status] ?? 'Students must apply before both the job and the drive deadline.'}
      {...props}
    />
  )
}
