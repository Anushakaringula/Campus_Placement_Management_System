const rupees = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 2, minimumFractionDigits: 0 })

/** Salary is annual compensation in INR, for example "₹8,50,000 per year". */
export const formatSalary = (salary) => (salary == null ? null : `${rupees.format(salary)} per year`)

/** Formats a backend date (YYYY-MM-DD) without shifting it between time zones. */
export function formatDate(date) {
  if (!date) return null
  return new Intl.DateTimeFormat('en-IN', { day: 'numeric', month: 'short', year: 'numeric', timeZone: 'UTC' }).format(
    new Date(`${date}T00:00:00Z`),
  )
}

export const formatMinimumCgpa = (cgpa) => (cgpa == null ? 'No minimum' : Number(cgpa).toFixed(2))
export const formatGraduationYears = (years) => (years.length === 0 ? 'Any year' : years.join(', '))

/** Date part of a backend timestamp such as 2026-12-23T12:25:38. */
export const formatTimestampDate = (timestamp) => (timestamp ? formatDate(timestamp.slice(0, 10)) : null)

/** `from` and `to` are YYYY-MM-DD or empty, and both days are included. ISO dates sort as text. */
export function isWithinDates(timestamp, { from, to }) {
  const day = timestamp.slice(0, 10)
  return (!from || day >= from) && (!to || day <= to)
}

const time = new Intl.DateTimeFormat('en-IN', { hour: 'numeric', minute: '2-digit', hour12: true, timeZone: 'UTC' })
/** Such as "9:00 am". */
export const formatTime = (timestamp) => time.format(new Date(`${timestamp}Z`))

/** Times of a slot or drive in India, such as "9:00 am to 1:00 pm". Null for an older drive without a time. */
export const formatTimeRange = ({ startAt, endAt }) =>
  startAt ? `${formatTime(startAt)} to ${formatTime(endAt)}` : null

/** Such as "15 Jan 2027, 9:00 am to 1:00 pm IST". A slot always lies within one day. */
export const formatPeriod = ({ startAt, endAt }) =>
  `${formatTimestampDate(startAt)}, ${formatTimeRange({ startAt, endAt })} IST`

/** The date and time of a drive, or only the date for an older drive without a time. */
export const formatDrivePeriod = (drive) => (drive.startAt ? formatPeriod(drive) : formatDate(drive.driveDate))

/** A backend timestamp in Indian time, such as "15 Jan 2027, 10:30 am IST". It is never shifted to the browser's zone. */
export function formatDateTime(timestamp) {
  const text = new Intl.DateTimeFormat('en-IN', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
    hour12: true,
    timeZone: 'UTC',
  }).format(new Date(`${timestamp}Z`))
  return `${text} IST`
}

/** Such as "1 job" and "2 jobs". */
export const plural = (count, one, many = `${one}s`) => `${count} ${count === 1 ? one : many}`
