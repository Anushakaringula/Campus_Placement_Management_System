export const ROUND_TYPES = {
  APTITUDE: 'Aptitude test',
  TECHNICAL_MCQ: 'Technical MCQ',
  CODING: 'Coding round',
  GROUP_DISCUSSION: 'Group discussion',
  TECHNICAL_INTERVIEW: 'Technical interview',
  HR_INTERVIEW: 'HR interview',
  CUSTOM: 'Custom round',
}

export const ROUND_STATUSES = {
  PLANNED: { label: 'Planned', tone: 'neutral' },
  OPEN: { label: 'Open', tone: 'info' },
  PUBLISHED: { label: 'Results published', tone: 'success' },
  SKIPPED: { label: 'Skipped', tone: 'neutral' },
  CANCELLED: { label: 'Cancelled', tone: 'danger' },
}

export const RESULT_STATUSES = {
  PENDING: { label: 'Pending', tone: 'neutral' },
  PRESENT: { label: 'Present', tone: 'info' },
  PASSED: { label: 'Passed', tone: 'success' },
  FAILED: { label: 'Failed', tone: 'danger' },
  ABSENT: { label: 'Absent', tone: 'warning' },
}

export const RESULT_OPTIONS = Object.entries(RESULT_STATUSES).map(([key, { label }]) => [key, label])

/** A published result can only be corrected to one of these. */
export const FINAL_RESULT_OPTIONS = RESULT_OPTIONS.filter(([key]) => ['PASSED', 'FAILED', 'ABSENT'].includes(key))

/** The state comes from the backend, which never reveals a result before it is published. */
export const STUDENT_ROUND_STATES = {
  UPCOMING: { label: 'Upcoming', tone: 'neutral' },
  SCHEDULED: { label: 'You are invited', tone: 'info' },
  AWAITING_RESULT: { label: 'Waiting for the result', tone: 'info' },
  PASSED: { label: 'Passed', tone: 'success' },
  FAILED: { label: 'Not passed', tone: 'danger' },
  ABSENT: { label: 'Absent', tone: 'warning' },
  NOT_TAKEN: { label: 'Did not take part', tone: 'neutral' },
  NOT_HELD: { label: 'Not held', tone: 'neutral' },
  CANCELLED: { label: 'Cancelled', tone: 'danger' },
}

/** Candidates still in the process whose result is not decided. */
export const waitingFor = (counts) => counts.pending + counts.present - counts.left

export const roundStats = (counts) => [
  ['Candidates', counts.candidates],
  ['Waiting for a result', waitingFor(counts)],
  ['Passed', counts.passed],
  ['Failed', counts.failed],
  ['Absent', counts.absent],
]

/** Such as "75%". A dash if there is nothing to divide by. */
export const percent = (part, whole) => (whole > 0 ? `${Math.round((part / whole) * 100)}%` : '–')
