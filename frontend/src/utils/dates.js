// Days are YYYY-MM-DD and months YYYY-MM. All arithmetic is in UTC, so the browser's time zone cannot shift a day.

export const WEEKDAYS = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun']

const iso = (date) => date.toISOString().slice(0, 10)
const parse = (day) => new Date(`${day}T00:00:00Z`)

/** Today in India, whatever the browser's time zone. */
export const todayInIndia = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Kolkata' }).format(new Date())

export function addDays(day, count) {
  const date = parse(day)
  date.setUTCDate(date.getUTCDate() + count)
  return iso(date)
}

export function addMonths(month, count) {
  const date = parse(`${month}-01`)
  date.setUTCMonth(date.getUTCMonth() + count)
  return iso(date).slice(0, 7)
}

export const monthName = (month) =>
  new Intl.DateTimeFormat('en-IN', { month: 'long', year: 'numeric', timeZone: 'UTC' }).format(parse(`${month}-01`))

/** The seven days from Monday to Sunday around a day. */
export function weekOf(day) {
  const monday = addDays(day, -((parse(day).getUTCDay() + 6) % 7))
  return WEEKDAYS.map((_, i) => addDays(monday, i))
}

/** All weeks that a month touches, including the days of other months that complete them. */
export function weeksOf(month) {
  const weeks = [weekOf(`${month}-01`)]
  while (addDays(weeks.at(-1)[6], 1).startsWith(month)) weeks.push(weekOf(addDays(weeks.at(-1)[6], 1)))
  return weeks
}

/** An invalid text in the address must not break the page. */
export const isDay = (text) => /^\d{4}-\d{2}-\d{2}$/.test(text ?? '') && !Number.isNaN(parse(text).getTime()) && iso(parse(text)) === text
