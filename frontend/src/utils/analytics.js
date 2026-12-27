import { formatSalary } from './format'

// Checked for colour blindness with each other, and against the white background.
export const CHART_COLORS = ['#3b6ea5', '#0f9f8f']

/** The backend sends null when there is nothing to divide by. That is not 0%. */
export const formatRate = (rate) => (rate == null ? '–' : `${rate}%`)

/** A packages cell. Most rows of a new season have none yet. */
export const formatPackage = (amount) => formatSalary(amount)?.replace(' per year', '') ?? '–'

const month = new Intl.DateTimeFormat('en-IN', { month: 'short', year: 'numeric', timeZone: 'UTC' })
/** "2027-01" becomes "Jan 2027". */
export const formatMonth = (value) => month.format(new Date(`${value}-01T00:00:00Z`))

/** Each stage counts applications, so it is a part of the stage before. */
export const funnelStages = (funnel) => [
  ['Applications', funnel.applications],
  ['Shortlisted', funnel.shortlisted],
  ['Selected', funnel.selected],
  ['Offer released', funnel.offered],
  ['Offer accepted', funnel.accepted],
]

/** For the DataTable: numbers on the right, and 0 stays visible. */
export const numberColumn = (heading, field, format = String) => ({
  heading,
  align: 'right',
  render: (row) => format(row[field]),
})

export const TPO_REPORTS = [
  ['STUDENT_PLACEMENTS', 'Student placements', 'One row for each selection, with the newest offer.'],
  ['UNPLACED_STUDENTS', 'Unplaced students', 'Placed by no company. Follows only the branch and batch filters.'],
  ['JOB_APPLICATIONS', 'Job applications', 'One row for each application.'],
  ['ROUND_RESULTS', 'Round results', 'Published results only.'],
  ['OFFERS', 'Offers', 'Every offer, with its present status.'],
  ['BRANCH_PLACEMENTS', 'Branch-wise placements', 'The branch table of this page.'],
  ['COMPANY_RECRUITMENT', 'Company recruitment', 'The company table of this page.'],
  ['JOB_STATISTICS', 'Job statistics', 'Applications, selections, offers and rounds of each job.'],
]

export const COMPANY_REPORTS = [
  ['JOB_STATISTICS', 'Job statistics', 'The job table of this page.'],
  ['JOB_APPLICATIONS', 'Applications', 'One row for each applicant and job.'],
  ['ROUND_RESULTS', 'Round results', 'Published results only, without your internal feedback.'],
  ['OFFERS', 'Offers', 'Every offer, with its present status.'],
]
