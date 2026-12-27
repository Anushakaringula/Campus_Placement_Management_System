import client from './client'
import { getCsv } from './files'

/** Empty filters are not sent. */
const clean = (filters) => Object.fromEntries(Object.entries(filters).filter(([, value]) => value))

// The filters of both roles: branch, graduationYear, companyId, jobId, from, to.
export const getTpoAnalytics = async (filters) => (await client.get('/tpo/analytics', { params: clean(filters) })).data
export const getCompanyAnalytics = async (filters) =>
  (await client.get('/company/analytics', { params: clean(filters) })).data

/** `role` is "tpo" or "company", `report` such as OFFERS. The report uses the same filters as the page. */
export const getReport = (role, report, filters) => getCsv(`/${role}/reports/${report}`, clean(filters))
