/*
 * These rules mirror the backend DTOs (RegisterRequest, LoginRequest, ResetPasswordRequest,
 * StudentRequest, CompanyRequest, CompanyCreateRequest, JobRequest, SlotRequest and BookingRequest). The backend remains the authority. Each validator returns
 * an object of { field: message }, which is empty when the form is valid.
 */
const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

const withoutEmpty = (errors) =>
  Object.fromEntries(Object.entries(errors).filter(([, message]) => message))

function emailError(email) {
  const value = email.trim()
  if (!value) return 'Email is required'
  if (!EMAIL.test(value)) return 'Enter a valid email address'
  if (value.length > 150) return 'Email must be 150 characters or fewer'
}

function newPasswordError(password) {
  if (!password.trim()) return 'Password is required'
  if (password.length < 8 || password.length > 64) return 'Password must be 8 to 64 characters'
  // BCrypt only uses the first 72 bytes, so the backend rejects anything longer.
  if (new TextEncoder().encode(password).length > 72) return 'Password is too long'
}

export function validateLogin({ email, password }) {
  return withoutEmpty({
    email: emailError(email),
    password: password.trim() ? '' : 'Password is required',
  })
}

export const validateForgotPassword = ({ email }) => withoutEmpty({ email: emailError(email) })

function confirmPasswordError(password, confirmPassword) {
  if (!confirmPassword) return 'Confirm your password'
  if (confirmPassword !== password) return 'Passwords do not match'
}

export const validateNewPassword = ({ password, confirmPassword }) =>
  withoutEmpty({
    password: newPasswordError(password),
    confirmPassword: confirmPasswordError(password, confirmPassword),
  })

export function validateRegistration({ name, email }) {
  let nameError = ''
  if (!name.trim()) nameError = 'Full name is required'
  else if (name.trim().length > 100) nameError = 'Name must be 100 characters or fewer'

  return withoutEmpty({
    name: nameError,
    email: emailError(email),
  })
}

const percentageError = (value) =>
  value.trim() && (!/^\d{1,3}(\.\d{1,2})?$/.test(value.trim()) || Number(value) > 100)
    ? 'Enter a percentage from 0 to 100 with up to 2 decimals'
    : ''

const countError = (value) =>
  value.trim() && (!/^\d{1,3}$/.test(value.trim()) || Number(value) > 100) ? 'Enter a whole number from 0 to 100' : ''

function preDegreeErrors(qualification, percentage) {
  if (percentage.trim() && !qualification)
    return {
      preDegreeQualification: 'Choose what this percentage is for',
      preDegreePercentage: percentageError(percentage),
    }
  if (qualification && !percentage.trim()) return { preDegreePercentage: 'Add the percentage for this qualification' }
  return { preDegreePercentage: percentageError(percentage) }
}

function backlogErrors(active, total) {
  const errors = { activeBacklogs: countError(active), totalBacklogs: countError(total) }
  if (errors.activeBacklogs || errors.totalBacklogs) return errors
  if (total.trim() && !active.trim()) return { activeBacklogs: 'Enter 0 if you have none' }
  if (active.trim() && !total.trim()) return { totalBacklogs: 'Enter 0 if you never had one' }
  if (Number(active) > Number(total)) return { activeBacklogs: 'Active backlogs cannot be more than total backlogs' }
  return {}
}

export function validateProfile(form) {
  const { rollNumber, branch, graduationYear, cgpa, phoneNumber } = form
  const errors = {}
  const roll = rollNumber.trim()
  const year = graduationYear.trim()
  const score = cgpa.trim()
  const phone = phoneNumber.trim()

  if (!roll) errors.rollNumber = 'Roll number is required'
  else if (roll.length > 30) errors.rollNumber = 'Roll number must be 30 characters or fewer'
  else if (!/^[A-Za-z0-9/-]+$/.test(roll)) errors.rollNumber = 'Use only letters, numbers, hyphens and slashes'

  if (!branch) errors.branch = 'Choose your branch'

  if (!year) errors.graduationYear = 'Graduation year is required'
  else if (!/^\d{4}$/.test(year) || Number(year) < 2000 || Number(year) > 2100)
    errors.graduationYear = 'Enter a year between 2000 and 2100'

  if (!score) errors.cgpa = 'CGPA is required'
  else if (!/^\d{1,2}(\.\d{1,2})?$/.test(score) || Number(score) > 10)
    errors.cgpa = 'Enter a value from 0 to 10 with up to 2 decimals'

  Object.assign(
    errors,
    withoutEmpty({
      tenthPercentage: percentageError(form.tenthPercentage),
      ...preDegreeErrors(form.preDegreeQualification, form.preDegreePercentage),
      ...backlogErrors(form.activeBacklogs, form.totalBacklogs),
    }),
  )

  if (phone && !/^\d{10}$/.test(phone)) errors.phoneNumber = 'Phone number must contain 10 digits'

  return errors
}

const tooLong = (value, max, label) => (value.trim().length > max ? `${label} must be ${max} characters or fewer` : '')

export function validateCompany({ companyName, website, industry, location, contactPerson, contactEmail }) {
  const site = website.trim()
  let websiteError = tooLong(website, 255, 'Website')
  if (site && !/^https?:\/\/\S+$/.test(site)) websiteError = 'Start the address with http:// or https://'

  return withoutEmpty({
    companyName: companyName.trim() ? tooLong(companyName, 150, 'Company name') : 'Company name is required',
    website: websiteError,
    industry: tooLong(industry, 100, 'Industry'),
    location: tooLong(location, 150, 'Location'),
    contactPerson: tooLong(contactPerson, 100, 'Contact person'),
    contactEmail: contactEmail.trim() ? emailError(contactEmail) : '',
  })
}

export function validateNewCompany(form) {
  return {
    ...withoutEmpty({
      representativeName: form.representativeName.trim()
        ? tooLong(form.representativeName, 100, 'Representative name')
        : 'Representative name is required',
      email: emailError(form.email),
      password: newPasswordError(form.password),
    }),
    ...validateCompany(form),
  }
}

/** Only the title is needed for a draft. The backend checks the rest when publishing. */
const vacanciesError = (value) =>
  !/^\d{1,5}$/.test(value.trim()) || Number(value) < 1 || Number(value) > 10000 ? 'Enter a whole number from 1 to 10,000' : ''

export const validateVacancies = ({ vacancies }) => withoutEmpty({ vacancies: vacanciesError(vacancies) })

export function validateJob(form) {
  const { title, description, location, minimumCgpa, salary } = form
  const cgpa = minimumCgpa.trim()
  const pay = salary.trim()

  return withoutEmpty({
    title: title.trim() ? tooLong(title, 150, 'Job title') : 'Job title is required',
    description: description.length > 10000 ? 'Description must be 10,000 characters or fewer' : '',
    location: tooLong(location, 150, 'Location'),
    salary:
      pay && !/^\d{1,8}(\.\d{1,2})?$/.test(pay) ? 'Enter rupees per year as a plain number, such as 850000' : '',
    vacancies: form.vacancies.trim() ? vacanciesError(form.vacancies) : '',
    minimumCgpa:
      cgpa && (!/^\d{1,2}(\.\d{1,2})?$/.test(cgpa) || Number(cgpa) > 10)
        ? 'Enter a value from 0 to 10 with up to 2 decimals'
        : '',
    minimumTenthPercentage: percentageError(form.minimumTenthPercentage),
    minimumPreDegreePercentage: percentageError(form.minimumPreDegreePercentage),
    maximumActiveBacklogs: countError(form.maximumActiveBacklogs),
    maximumTotalBacklogs: countError(form.maximumTotalBacklogs),
  })
}

const WEB_LINK = /^https?:\/\/[^\s/?#]+\S*$/

/** The link counts only if the student chose to use one. */
export function validateApplication({ resume, resumeUrl }) {
  if (resume !== 'LINK') return {}
  const link = resumeUrl.trim()
  let error = link ? tooLong(resumeUrl, 255, 'Resume link') : 'Enter the link to your resume'
  if (link && !WEB_LINK.test(link)) error = 'Enter a full link that starts with http:// or https://'
  return withoutEmpty({ resumeUrl: error })
}

const reasonError = (reason, max, missing) => (reason.trim() ? tooLong(reason, max, 'Reason') : missing)

export const validateRejection = ({ reason }) =>
  withoutEmpty({ reason: reasonError(reason, 500, 'Tell the student what to correct') })

export const validateApplicantRejection = ({ reason }) =>
  withoutEmpty({ reason: reasonError(reason, 500, 'Enter a reason') })

/** `driveDate` is unknown while a slot is being chosen. The backend then compares the dates. */
function registrationDeadlineError(deadline, driveDate) {
  if (!deadline) return 'Registration deadline is required'
  if (driveDate && deadline > driveDate) return 'The registration deadline cannot be after the drive date'
}

function driveVenueError(mode, venue) {
  if (!mode || mode === 'ONLINE') return ''
  return venue.trim() ? tooLong(venue, 255, 'Venue') : 'Add a venue for an offline or hybrid drive'
}

/** Pass the saved `drive` when editing. Its company and time cannot be edited. */
export function validateDrive({ title, companyId, slotId, registrationDeadline, mode, venue }, drive) {
  return withoutEmpty({
    companyId: drive || companyId ? '' : 'Choose a company',
    slotId: drive || slotId ? '' : 'Choose a slot',
    title: tooLong(title, 150, 'Title'),
    registrationDeadline: registrationDeadlineError(registrationDeadline, drive?.driveDate),
    mode: mode ? '' : 'Choose a mode',
    venue: driveVenueError(mode, venue),
  })
}

export const validateReschedule = ({ slotId, registrationDeadline }) =>
  withoutEmpty({
    slotId: slotId ? '' : 'Choose a slot',
    registrationDeadline: registrationDeadlineError(registrationDeadline),
  })

/** The backend checks that the slot is in the future and overlaps no other slot. */
export function validateSlot({ date, startAt, endAt, notes }) {
  let endError = ''
  if (!endAt) endError = 'End time is required'
  else if (startAt && endAt <= startAt) endError = 'The end time must be after the start time'

  return withoutEmpty({
    date: date ? '' : 'Date is required',
    startAt: startAt ? '' : 'Start time is required',
    endAt: endError,
    notes: tooLong(notes, 500, 'Notes'),
  })
}

export const validateBlock = ({ reason }) =>
  withoutEmpty({ reason: reasonError(reason, 255, 'Say why the slot is blocked') })

export function validateBooking(form, slot) {
  const participants = form.expectedParticipants.trim()

  return withoutEmpty({
    driveTitle: form.driveTitle.trim() ? tooLong(form.driveTitle, 150, 'Drive title') : 'Drive title is required',
    mode: form.mode ? '' : 'Choose a mode',
    expectedParticipants:
      /^\d{1,6}$/.test(participants) && Number(participants) >= 1 && Number(participants) <= 100000
        ? ''
        : 'Enter a whole number from 1 to 100000',
    registrationDeadline: registrationDeadlineError(form.registrationDeadline, slot.startAt.slice(0, 10)),
    recruitmentRounds: form.recruitmentRounds.trim()
      ? tooLong(form.recruitmentRounds, 2000, 'Recruitment rounds')
      : 'Describe the recruitment rounds',
    infrastructureRequirements: tooLong(form.infrastructureRequirements, 2000, 'Infrastructure requirements'),
    additionalNotes: tooLong(form.additionalNotes, 2000, 'Additional notes'),
  })
}

export const validateBookingApproval = ({ registrationDeadline, venue }, booking) =>
  withoutEmpty({
    registrationDeadline: registrationDeadlineError(registrationDeadline, booking.requestedStartAt.slice(0, 10)),
    venue: driveVenueError(booking.mode, venue),
  })

export const validateBookingRejection = ({ reason }) =>
  withoutEmpty({ reason: reasonError(reason, 500, 'Tell the company why') })

/** The backend checks that the time is in the future, using its own clock. */
/** Errors of the place, for an interview or a round. */
function validatePlace({ mode, venue, meetingLink }, event) {
  let linkError = ''
  if (mode === 'ONLINE') {
    if (!meetingLink.trim()) linkError = `Add a meeting link for an online ${event}`
    else if (!WEB_LINK.test(meetingLink.trim())) linkError = 'Enter a full link that starts with http:// or https://'
    else linkError = tooLong(meetingLink, 500, 'Meeting link')
  }

  let venueError = ''
  if (mode === 'OFFLINE')
    venueError = venue.trim() ? tooLong(venue, 255, 'Venue') : `Add a venue for an offline ${event}`

  return { venue: venueError, meetingLink: linkError }
}

export function validateInterview(form) {
  const { roundName, scheduledAt, durationMinutes, mode } = form
  return withoutEmpty({
    roundName: roundName.trim() ? tooLong(roundName, 100, 'Round name') : 'Round name is required',
    scheduledAt: scheduledAt ? '' : 'Interview date and time are required',
    durationMinutes:
      !/^\d{1,3}$/.test(durationMinutes.trim()) || Number(durationMinutes) < 15 || Number(durationMinutes) > 480
        ? 'Enter a whole number from 15 to 480'
        : '',
    mode: mode ? '' : 'Choose a mode',
    ...validatePlace(form, 'interview'),
  })
}

/** The backend checks that the deadline is in the future, using its own clock. */
export function validateOffer(form) {
  const pay = form.annualCompensation.trim()
  const deadlineDay = form.acceptanceDeadline.slice(0, 10)
  let joiningError = ''
  if (!form.joiningDate) joiningError = 'Joining date is required'
  else if (form.joiningDate < deadlineDay) joiningError = 'The joining date cannot be before the acceptance deadline'

  return withoutEmpty({
    jobTitle: form.jobTitle.trim() ? tooLong(form.jobTitle, 150, 'Job title') : 'Job title is required',
    annualCompensation:
      /^\d{1,8}(\.\d{1,2})?$/.test(pay) && Number(pay) > 0
        ? ''
        : 'Enter rupees per year as a plain number, such as 850000',
    employmentType: form.employmentType ? '' : 'Choose an employment type',
    workLocation: form.workLocation.trim() ? tooLong(form.workLocation, 150, 'Work location') : 'Work location is required',
    joiningDate: joiningError,
    acceptanceDeadline: form.acceptanceDeadline ? '' : 'Acceptance deadline is required',
    additionalInstructions: tooLong(form.additionalInstructions, 2000, 'Instructions'),
  })
}

/** This year, its neighbours, and the years that are already saved. */
export function nearbyYears(saved = []) {
  const thisYear = new Date().getFullYear()
  return [...new Set([...saved.map(String), ...Array.from({ length: 7 }, (_, i) => String(thisYear - 1 + i))])].sort()
}

/** The same rules as PlacementPolicyService, so contradictions are shown before the confirmation. */
export function validatePolicy(form) {
  const dream = form.placedStudents === 'DREAM_JOBS'
  const fromAcceptance = form.placementStartsAt === 'OFFER_ACCEPTANCE'
  const maximum = form.maximumAcceptedOffers.trim()
  const salary = dream ? form.dreamMinimumSalary.trim() : ''
  const increase = dream ? form.dreamMinimumIncrease.trim() : ''

  let maximumError = ''
  if (maximum && (!/^\d+$/.test(maximum) || Number(maximum) < 1 || Number(maximum) > 20)) {
    maximumError = 'Enter a whole number from 1 to 20, or leave it empty'
  } else if (Number(maximum) === 1 && fromAcceptance && form.placedStudents !== 'NO_JOBS') {
    maximumError =
      'Placed students have already accepted 1 offer, so they could apply but never accept. Allow at least 2, or do not let placed students apply'
  }

  let salaryError = ''
  if (salary && !(/^\d{1,8}(\.\d{1,2})?$/.test(salary) && Number(salary) > 0)) {
    salaryError = 'Enter rupees per year as a plain number, such as 1000000'
  } else if (dream && !salary && !increase) {
    salaryError = 'Enter a minimum salary, a minimum increase, or both'
  }

  let increaseError = ''
  if (increase && !(/^\d{1,4}(\.\d{1,2})?$/.test(increase) && Number(increase) > 0 && Number(increase) <= 1000)) {
    increaseError = 'Enter a percentage above 0 and up to 1000'
  } else if (increase && !fromAcceptance) {
    increaseError =
      'A selected student may not have an accepted offer to compare with. Leave this empty, or let restrictions begin at the acceptance of an offer'
  }

  return withoutEmpty({
    dreamMinimumSalary: salaryError,
    dreamMinimumIncrease: increaseError,
    maximumAcceptedOffers: maximumError,
  })
}

/** The schedule is optional while the process is being planned. */
export const validateRound = (form) =>
  withoutEmpty({
    type: form.type ? '' : 'Choose a round type',
    name: form.name.trim() ? tooLong(form.name, 100, 'Round name') : 'Round name is required',
    instructions: tooLong(form.instructions, 2000, 'Instructions'),
    ...validatePlace(form, 'round'),
  })
