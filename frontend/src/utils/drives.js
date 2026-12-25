import { formatDate } from './format'

export const DRIVE_STATUSES = {
  SCHEDULED: { label: 'Scheduled', tone: 'info' },
  ONGOING: { label: 'Ongoing', tone: 'success' },
  COMPLETED: { label: 'Completed', tone: 'neutral' },
  CANCELLED: { label: 'Cancelled', tone: 'danger' },
}

export const DRIVE_MODES = { ONLINE: 'Online', OFFLINE: 'Offline', HYBRID: 'Hybrid' }

/** A drive created before slots existed. The TPO must assign a slot before it can be edited or started. */
export const needsSlot = (drive) => !drive.startAt && !hasEnded(drive)

export const hasEnded = (drive) => drive.status === 'COMPLETED' || drive.status === 'CANCELLED'

/** Why a drive takes no new applications, or null while registration is open. */
export function driveNotice(drive) {
  if (drive.status === 'CANCELLED') return 'This drive was cancelled. Its jobs take no new applications.'
  if (drive.status === 'COMPLETED') return 'This drive is completed. Its jobs take no new applications.'
  if (!drive.registrationOpen)
    return `Registration closed on ${formatDate(drive.registrationDeadline)}. Its jobs take no new applications.`
  return null
}

/** Last day to apply: the earlier of the job and drive deadlines. ISO dates sort as text. */
export const lastDayToApply = ({ applicationDeadline, drive }) =>
  drive?.registrationDeadline && drive.registrationDeadline < applicationDeadline
    ? drive.registrationDeadline
    : applicationDeadline

export const driveStats = (counts) => [
  ['Total', counts.total],
  ['Scheduled', counts.scheduled],
  ['Ongoing', counts.ongoing],
  ['Completed', counts.completed],
  ['Cancelled', counts.cancelled],
]
