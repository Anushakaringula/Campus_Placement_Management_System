import { formatGraduationYears, formatMinimumCgpa } from './format'

export const JOB_STATUSES = {
  DRAFT: { label: 'Draft', tone: 'neutral' },
  PUBLISHED: { label: 'Published', tone: 'success' },
  EXPIRED: { label: 'Expired', tone: 'warning' },
  CLOSED: { label: 'Closed', tone: 'neutral' },
}

/**
 * The database keeps an expired job as PUBLISHED. The backend tells us when the
 * deadline has passed, and the screen shows that as "Expired".
 */
export const displayStatus = (job) => (job.status === 'PUBLISHED' && job.expired ? 'EXPIRED' : job.status)

export function matchesSearch(item, keys, query) {
  const term = query.trim().toLowerCase()
  return (
    !term ||
    keys.some((key) =>
      String(item[key] ?? '')
        .toLowerCase()
        .includes(term),
    )
  )
}

/** Unique [value, label] pairs for a filter, in alphabetical order. */
export const optionsFrom = (items, getValue) =>
  [...new Set(items.map(getValue))].sort((a, b) => a.localeCompare(b)).map((value) => [value, value])

// A standard code, or the original text of an older profile.
export const branchKey = (item) => item.branch.toUpperCase()
export const branchOptions = (items) => optionsFrom(items, branchKey)

/** [label, value] pairs of the job's rules. CGPA and year are always listed, the others only if the company set them. */
export function eligibilityRules(job) {
  const atMost = (count) => (count === 0 ? 'None' : `At most ${count}`)
  const optional = [
    ['Branches', job.eligibleBranches.length > 0, () => job.eligibleBranches.map(({ code }) => code).join(', ')],
    ['Minimum 10th percentage', job.minimumTenthPercentage != null, () => `${Number(job.minimumTenthPercentage)}%`],
    [
      'Minimum 12th / PUC / Diploma percentage',
      job.minimumPreDegreePercentage != null,
      () => `${Number(job.minimumPreDegreePercentage)}%`,
    ],
    ['Active backlogs', job.maximumActiveBacklogs != null, () => atMost(job.maximumActiveBacklogs)],
    ['Total backlogs', job.maximumTotalBacklogs != null, () => atMost(job.maximumTotalBacklogs)],
    ['Required skills', job.requiredSkills.length > 0, () => job.requiredSkills.join(', ')],
  ]

  return [
    ['Minimum CGPA', formatMinimumCgpa(job.minimumCgpa)],
    ['Graduation year', formatGraduationYears(job.graduationYears)],
    ...optional.filter(([, isSet]) => isSet).map(([label, , text]) => [label, text()]),
  ]
}

/** [label, number] pairs for a dashboard. */
export const jobStats = (counts) => [
  ['Total', counts.total],
  ['Draft', counts.draft],
  ['Published', counts.open],
  ['Expired', counts.expired],
  ['Closed', counts.closed],
]
