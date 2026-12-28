import { formatDate, formatDateTime, formatSalary } from './format'
import { EMPLOYMENT_TYPES } from './offers'
import { PLACED_STUDENT_RULES, PLACEMENT_STARTS } from './policy'
import { formatFileSize } from './resumes'

/** `path` is the TPO's page for one record. Jobs, interviews, resumes and rounds have no such page. */
export const AUDIT_RESOURCES = {
  STUDENT: { label: 'Student', path: '/tpo/students' },
  COMPANY: { label: 'Company', path: '/tpo/companies' },
  JOB: { label: 'Job' },
  SLOT: { label: 'Drive slot', path: '/tpo/slots' },
  BOOKING_REQUEST: { label: 'Booking request', path: '/tpo/booking-requests' },
  DRIVE: { label: 'Placement drive', path: '/tpo/drives' },
  APPLICATION: { label: 'Application', path: '/tpo/applications' },
  INTERVIEW: { label: 'Interview' },
  RESUME: { label: 'Resume' },
  ROUND: { label: 'Recruitment round' },
  OFFER: { label: 'Offer', path: '/tpo/offers' },
  PLACEMENT_POLICY: { label: 'Placement policy' },
}

/** The same values as the backend's AuditAction, grouped by resource. */
const ACTIONS = {
  STUDENT: {
    STUDENT_VERIFIED: 'Profile verified',
    STUDENT_RETURNED: 'Profile returned',
    STUDENT_RESUBMITTED: 'Profile sent for review again',
    STUDENT_IMPORTED: 'Student imported',
  },
  COMPANY: {
    COMPANY_CREATED: 'Company account created',
    COMPANY_UPDATED: 'Company profile updated',
  },
  JOB: {
    JOB_CREATED: 'Job created',
    JOB_UPDATED: 'Job updated',
    JOB_PUBLISHED: 'Job published',
    JOB_CLOSED: 'Job closed',
    JOB_VACANCIES_CHANGED: 'Vacancies changed',
    JOB_ROUNDS_REORDERED: 'Order of rounds changed',
  },
  SLOT: {
    SLOT_CREATED: 'Slot created',
    SLOT_UPDATED: 'Slot updated',
    SLOT_BLOCKED: 'Slot blocked',
    SLOT_UNBLOCKED: 'Slot unblocked',
  },
  BOOKING_REQUEST: {
    BOOKING_REQUESTED: 'Slot requested',
    BOOKING_APPROVED: 'Booking approved',
    BOOKING_REJECTED: 'Booking rejected',
    BOOKING_CANCELLED: 'Booking cancelled',
  },
  DRIVE: {
    DRIVE_CREATED: 'Drive created',
    DRIVE_UPDATED: 'Drive updated',
    DRIVE_RESCHEDULED: 'Drive rescheduled',
    DRIVE_STARTED: 'Drive started',
    DRIVE_COMPLETED: 'Drive completed',
    DRIVE_CANCELLED: 'Drive cancelled',
  },
  APPLICATION: {
    APPLICATION_SUBMITTED: 'Application submitted',
    APPLICATION_SHORTLISTED: 'Applicant shortlisted',
    APPLICATION_SELECTED: 'Applicant selected',
    APPLICATION_REJECTED: 'Applicant rejected',
    APPLICATION_WITHDRAWN: 'Application withdrawn',
    APPLICATION_REOPENED: 'Application reopened',
  },
  INTERVIEW: {
    INTERVIEW_SCHEDULED: 'Interview scheduled',
    INTERVIEW_RESCHEDULED: 'Interview changed',
    INTERVIEW_COMPLETED: 'Interview completed',
    INTERVIEW_CANCELLED: 'Interview cancelled',
  },
  RESUME: {
    RESUME_UPLOADED: 'Resume uploaded',
    RESUME_MADE_DEFAULT: 'Resume made the default',
    RESUME_DELETED: 'Resume deleted',
  },
  ROUND: {
    ROUND_ADDED: 'Round added',
    ROUND_UPDATED: 'Round updated',
    ROUND_DELETED: 'Round deleted',
    ROUND_OPENED: 'Round opened',
    ROUND_SKIPPED: 'Round skipped',
    ROUND_RESULTS_SAVED: 'Round results saved',
    ROUND_RESULTS_PUBLISHED: 'Round results published',
    ROUND_CANCELLED: 'Round cancelled',
    ROUND_RESULT_CORRECTED: 'Round result corrected',
  },
  OFFER: {
    OFFER_RELEASED: 'Offer released',
    OFFER_ACCEPTED: 'Offer accepted',
    OFFER_DECLINED: 'Offer declined',
    OFFER_REVOKED: 'Offer revoked',
    OFFER_EXPIRED: 'Offer expired',
  },
  PLACEMENT_POLICY: {
    POLICY_UPDATED: 'Placement policy changed',
  },
}

const ALL_ACTIONS = Object.assign({}, ...Object.values(ACTIONS))

/** [value, label] pairs for the filter: every action, or only those of one resource type. */
export const auditActionOptions = (resourceType) => Object.entries(ACTIONS[resourceType] ?? ALL_ACTIONS)

export const isActionOf = (action, resourceType) => !resourceType || action in (ACTIONS[resourceType] ?? {})

export const auditActionLabel = (action) => ALL_ACTIONS[action] ?? action
export const auditResourceLabel = (type) => AUDIT_RESOURCES[type]?.label ?? type

/** "minimumCgpa" becomes "Minimum cgpa", so a new field needs no change here. A few read better by hand. */
const FIELD_LABELS = {
  minimumCgpa: 'Minimum CGPA',
  minimumTenthPercentage: 'Minimum 10th percentage',
  minimumPreDegreePercentage: 'Minimum 12th, PUC or Diploma percentage',
  driveId: 'Placement drive ID',
  startAt: 'Start',
  endAt: 'End',
  scheduledAt: 'Date and time',
  durationMinutes: 'Duration (minutes)',
  sizeBytes: 'File size',
  placementStartsAt: 'Student counts as placed from',
  placedStudents: 'Placed students can apply for',
  dreamMinimumIncrease: 'Dream minimum increase (%)',
}

function fieldLabel(field) {
  const words = field.replace(/([A-Z])/g, (letter) => ` ${letter.toLowerCase()}`)
  return FIELD_LABELS[field] ?? words[0].toUpperCase() + words.slice(1)
}

/** Only fixed words such as status and mode are rewritten. A title such as "SDE" stays as it is. */
function formatValue(field, value) {
  if (value == null || value === '') return 'Empty'
  if (Array.isArray(value)) return value.length === 0 ? 'None' : value.join(', ')
  if (typeof value === 'boolean') return value ? 'Yes' : 'No'
  if (field === 'sizeBytes') return formatFileSize(value)
  if (field === 'salary' || field === 'annualCompensation') return formatSalary(value)
  if (field === 'dreamMinimumSalary') return formatSalary(value)
  if (field === 'placementStartsAt') return PLACEMENT_STARTS[value] ?? value
  if (field === 'placedStudents') return PLACED_STUDENT_RULES[value] ?? value
  if (field === 'employmentType') return EMPLOYMENT_TYPES[value] ?? value
  if (field === 'status' || field === 'mode') return value[0] + value.slice(1).toLowerCase()
  if (field.endsWith('At') || field === 'acceptanceDeadline') return formatDateTime(value)
  if (field.endsWith('Deadline') || field === 'joiningDate') return formatDate(value)
  return String(value)
}

/** One row per field, with the status first: { field, label, before, after }. */
export function auditChanges({ previousState, newState }) {
  const fields = [...new Set([...Object.keys(previousState ?? {}), ...Object.keys(newState)])]
  fields.sort((a, b) => (b === 'status') - (a === 'status') || fieldLabel(a).localeCompare(fieldLabel(b)))

  return fields.map((field) => ({
    id: field,
    label: fieldLabel(field),
    before: formatValue(field, previousState?.[field]),
    after: formatValue(field, newState[field]),
  }))
}
