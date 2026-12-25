export const APPLICATION_STATUSES = {
  APPLIED: { label: 'Applied', tone: 'neutral' },
  SHORTLISTED: { label: 'Shortlisted', tone: 'info' },
  SELECTED: { label: 'Selected', tone: 'success' },
  REJECTED: { label: 'Rejected', tone: 'danger' },
  WITHDRAWN: { label: 'Withdrawn', tone: 'warning' },
}

/*
 * These lists only decide which buttons to show. The backend's
 * ApplicationStatus enum checks every change again.
 */
const COMPANY_ACTIONS = {
  APPLIED: ['shortlist', 'reject'],
  SHORTLISTED: ['select', 'reject'],
}

export const companyActionsFor = (status) => COMPANY_ACTIONS[status] ?? []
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
