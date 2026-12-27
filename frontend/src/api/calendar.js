import client from './client'

const PATHS = { STUDENT: '/students/me/calendar', COMPANY: '/company/calendar', TPO: '/tpo/calendar' }

/** `from` and `to` are YYYY-MM-DD, and both days are included. Only the TPO can choose a company. */
export const getCalendar = async (role, { from, to, companyId }) =>
  (await client.get(PATHS[role], { params: { from, to, ...(companyId && { companyId }) } })).data
