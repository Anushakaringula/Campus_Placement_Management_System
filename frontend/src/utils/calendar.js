import { formatTime } from './format'

/** In the order of the legend. A colour never stands alone: each entry also names its type. */
export const EVENT_TYPES = {
  JOB_DEADLINE: { label: 'Application deadline', color: '#f47230' },
  DRIVE: { label: 'Placement drive', color: '#257de0' },
  ROUND: { label: 'Recruitment round', color: '#6a4ce2' },
  INTERVIEW: { label: 'Interview', color: '#008a17' },
  OFFER_DEADLINE: { label: 'Offer deadline', color: '#ee7fac' },
  SLOT: { label: 'Drive slot', color: '#00b894' },
  BOOKING_REQUEST: { label: 'Booking request', color: '#f2a600' },
}

const SLOT_TYPES = ['SLOT', 'BOOKING_REQUEST']

/** A student has nothing to do with slots. */
export const eventTypesFor = (role) =>
  Object.keys(EVENT_TYPES).filter((type) => role !== 'STUDENT' || !SLOT_TYPES.includes(type))

const STATUSES = {
  APPLIED: ['You applied', 'success'],
  OPEN: ['Open', 'info'],
  PUBLISHED: ['Published', 'success'],
  EXPIRED: ['Deadline passed', 'warning'],
  CLOSED: ['Closed', 'neutral'],
  SCHEDULED: ['Scheduled', 'info'],
  ONGOING: ['Ongoing', 'success'],
  COMPLETED: ['Completed', 'neutral'],
  CANCELLED: ['Cancelled', 'danger'],
  PLANNED: ['Planned', 'neutral'],
  RELEASED: ['Waiting for an answer', 'warning'],
  AVAILABLE: ['Available', 'success'],
  BLOCKED: ['Blocked', 'danger'],
  PENDING: ['Waiting for review', 'warning'],
}

export function eventStatus({ type, status }) {
  if (type === 'ROUND' && status === 'PUBLISHED') return ['Results published', 'success']
  return STATUSES[status] ?? [status, 'neutral']
}

/** What the entry is about, for its first line. */
export function eventTitle(event) {
  if (event.type === 'SLOT') return event.status === 'BLOCKED' ? 'Blocked slot' : 'Available slot'
  return event.title
}

/** Who it is about, for its second line. */
export function eventSubject(event) {
  if (event.type === 'SLOT') return event.title
  return [event.studentName, event.companyName].filter(Boolean).join(', ')
}

export function eventTime(event) {
  if (event.allDay) return event.type === 'JOB_DEADLINE' ? 'Until the end of the day' : 'All day'
  if (event.type === 'OFFER_DEADLINE') return `Until ${formatTime(event.startAt)}`
  return event.endAt ? `${formatTime(event.startAt)} to ${formatTime(event.endAt)}` : formatTime(event.startAt)
}

export const eventKey = (event) => `${event.type}-${event.id}`
export const isCancelled = (event) => event.status === 'CANCELLED'

/** The page where the record can be read or changed, as [path, text]. */
const LINKS = {
  STUDENT: {
    JOB_DEADLINE: (e) => (e.applicationId ? application('student', e) : [`/student/jobs/${e.id}`, 'Open the job']),
    // An ended drive has no page for students.
    DRIVE: (e) =>
      ['SCHEDULED', 'ONGOING'].includes(e.status) ? [`/student/drives/${e.id}`, 'Open the drive'] : application('student', e),
    ROUND: (e) => application('student', e),
    INTERVIEW: (e) => application('student', e),
    OFFER_DEADLINE: (e) => [`/student/offers/${e.id}`, 'Open the offer'],
  },
  COMPANY: {
    JOB_DEADLINE: (e) => [`/company/jobs/${e.id}`, 'Open the job'],
    DRIVE: (e) => [`/company/drives/${e.id}`, 'Open the drive'],
    ROUND: (e) => [`/company/jobs/${e.jobId}/rounds`, 'Manage the rounds'],
    INTERVIEW: (e) => application('company', e),
    OFFER_DEADLINE: (e) => [`/company/offers/${e.id}`, 'Open the offer'],
    SLOT: (e) => [`/company/slots/${e.id}/book`, 'Request this slot'],
    BOOKING_REQUEST: (e) => [`/company/booking-requests/${e.id}`, 'Open the request'],
  },
  TPO: {
    JOB_DEADLINE: () => ['/tpo/jobs', 'View job postings'],
    DRIVE: (e) => [`/tpo/drives/${e.id}`, 'Manage the drive'],
    ROUND: (e) => [`/tpo/recruitment/${e.jobId}`, 'View the recruitment'],
    INTERVIEW: (e) => application('tpo', e),
    OFFER_DEADLINE: (e) => [`/tpo/offers/${e.id}`, 'Open the offer'],
    SLOT: (e) => [`/tpo/slots/${e.id}`, 'Manage the slot'],
    BOOKING_REQUEST: (e) => [`/tpo/booking-requests/${e.id}`, 'Review the request'],
  },
}

const application = (role, event) => [`/${role}/applications/${event.applicationId}`, 'Open the application']

export const eventLink = (role, event) => LINKS[role][event.type](event)
