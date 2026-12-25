export const ROLES = { STUDENT: 'STUDENT', COMPANY: 'COMPANY', TPO: 'TPO' }

export const ROLE_LABELS = {
  STUDENT: 'Student',
  COMPANY: 'Company',
  TPO: 'Placement Office',
}

const HOME_PATHS = {
  STUDENT: '/student/dashboard',
  COMPANY: '/company/dashboard',
  TPO: '/tpo/dashboard',
}

export const homePathFor = (role) => HOME_PATHS[role] ?? '/'
