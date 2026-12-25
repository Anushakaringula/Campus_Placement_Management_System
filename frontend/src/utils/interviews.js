export const INTERVIEW_STATUSES = {
  SCHEDULED: { label: 'Scheduled', tone: 'info' },
  COMPLETED: { label: 'Completed', tone: 'success' },
  CANCELLED: { label: 'Cancelled', tone: 'danger' },
}

export const INTERVIEW_STATUS_OPTIONS = Object.entries(INTERVIEW_STATUSES).map(([key, { label }]) => [key, label])

export const INTERVIEW_MODES = { ONLINE: 'Online', OFFLINE: 'Offline' }

export const interviewStats = (counts) => [
  ['Upcoming', counts.upcoming],
  ['Completed', counts.completed],
]
