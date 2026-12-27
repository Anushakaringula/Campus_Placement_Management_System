export const APPLICATION_STATUSES = {
  APPLIED: { label: 'Applied', tone: 'neutral' },
  SHORTLISTED: { label: 'Shortlisted', tone: 'info' },
  SELECTED: { label: 'Selected', tone: 'success' },
  REJECTED: { label: 'Rejected', tone: 'danger' },
  WITHDRAWN: { label: 'Withdrawn', tone: 'neutral' },
}

/*
 * These lists only decide which buttons to show. The backend's
 * ApplicationStatus enum checks every change again.
 */
const COMPANY_ACTIONS = {
  APPLIED: ['shortlist', 'reject'],
  SHORTLISTED: ['select', 'reject'],
}

/** readyToSelect: shortlisted, and passed every mandatory round of the job. */
export const companyActionsFor = ({ status, readyToSelect }) =>
  (COMPANY_ACTIONS[status] ?? []).filter((action) => action !== 'select' || readyToSelect)
export const canWithdraw = (status) => status === 'APPLIED' || status === 'SHORTLISTED'

/** [label, number] pairs for StatList. */
export const applicationStats = (counts) => [
  ['Total', counts.total],
  ['Pending', counts.pending],
  ['Shortlisted', counts.shortlisted],
  ['Selected', counts.selected],
  ['Rejected', counts.rejected],
  ['Withdrawn', counts.withdrawn],
]

export const replaceById = (items, updated) => items.map((item) => (item.id === updated.id ? updated : item))

/** An uploaded one, or a link. */
export const hasResume = ({ resumeFileName, resumeUrl }) => Boolean(resumeFileName || resumeUrl)
