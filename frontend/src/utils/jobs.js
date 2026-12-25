export const JOB_STATUSES = {
  DRAFT: { label: 'Draft', tone: 'neutral' },
  PUBLISHED: { label: 'Published', tone: 'success' },
  EXPIRED: { label: 'Expired', tone: 'warning' },
  CLOSED: { label: 'Closed', tone: 'info' },
}

/**
 * The database keeps an expired job as PUBLISHED. The backend tells us when the
 * deadline has passed, and the screen shows that as "Expired".
 */
export const displayStatus = (job) => (job.status === 'PUBLISHED' && job.expired ? 'EXPIRED' : job.status)

export function matchesSearch(item, keys, query) {
  const term = query.trim().toLowerCase()
  return !term || keys.some((key) => String(item[key] ?? '').toLowerCase().includes(term))
}

/** Unique [value, label] pairs for a filter, in alphabetical order. */
export const optionsFrom = (items, getValue) =>
  [...new Set(items.map(getValue))].sort((a, b) => a.localeCompare(b)).map((value) => [value, value])

// Branch is free text, so "cse" and "CSE" are treated as one branch.
export const branchKey = (item) => item.branch.toUpperCase()
export const branchOptions = (items) => optionsFrom(items, branchKey)
