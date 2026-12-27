export const OFFER_STATUSES = {
  RELEASED: { label: 'Pending', tone: 'warning' },
  ACCEPTED: { label: 'Accepted', tone: 'success' },
  DECLINED: { label: 'Declined', tone: 'danger' },
  EXPIRED: { label: 'Expired', tone: 'neutral' },
  REVOKED: { label: 'Revoked', tone: 'danger' },
}

export const OFFER_STATUS_OPTIONS = Object.entries(OFFER_STATUSES).map(([key, { label }]) => [key, label])

export const EMPLOYMENT_TYPES = {
  FULL_TIME: 'Full time',
  INTERNSHIP: 'Internship',
  INTERNSHIP_THEN_FULL_TIME: 'Internship, then full time',
  CONTRACT: 'Contract',
}

/** Only decides whether to show the button. The backend checks it again. `offerStatus` is that of the newest offer. */
export const canReleaseOffer = ({ status, offerStatus }) =>
  status === 'SELECTED' && !['RELEASED', 'ACCEPTED'].includes(offerStatus)

/** [label, number] pairs for StatList. These count offers, not students. */
export const offerStats = (counts) => [
  ['Total offers', counts.total],
  ['Pending', counts.pending],
  ['Accepted', counts.accepted],
  ['Declined', counts.declined],
  ['Expired', counts.expired],
  ['Revoked', counts.revoked],
]

/** What happened after the release, with its date. Null while the offer is pending. */
export const closedLabel = {
  ACCEPTED: 'Accepted on',
  DECLINED: 'Declined on',
  EXPIRED: 'Expired on',
  REVOKED: 'Revoked on',
}
