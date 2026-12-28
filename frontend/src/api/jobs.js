import client from './client'

const textOrNull = (value) => value.trim() || null
const numberOrNull = (value) => (value.trim() ? Number(value) : null)
const companyJob = (id) => `/company/jobs/${encodeURIComponent(id)}`

// No status or company is sent: the backend decides both.
const toRequest = (form) => ({
  title: form.title.trim(),
  description: textOrNull(form.description),
  location: textOrNull(form.location),
  minimumCgpa: numberOrNull(form.minimumCgpa),
  minimumTenthPercentage: numberOrNull(form.minimumTenthPercentage),
  minimumPreDegreePercentage: numberOrNull(form.minimumPreDegreePercentage),
  maximumActiveBacklogs: numberOrNull(form.maximumActiveBacklogs),
  maximumTotalBacklogs: numberOrNull(form.maximumTotalBacklogs),
  // Empty lists mean that there is no such rule.
  graduationYears: form.graduationYears.map(Number),
  eligibleBranches: form.eligibleBranches,
  requiredSkills: form.requiredSkills,
  salary: numberOrNull(form.salary),
  vacancies: numberOrNull(form.vacancies),
  applicationDeadline: form.applicationDeadline || null,
  driveId: form.driveId ? Number(form.driveId) : null,
})

// Company: its own jobs only.
export const getCompanyJobs = async () => (await client.get('/company/jobs')).data
export const getCompanyJob = async (id) => (await client.get(companyJob(id))).data
export const createJob = async (form) => (await client.post('/company/jobs', toRequest(form))).data
export const updateJob = async (id, form) => (await client.put(companyJob(id), toRequest(form))).data
export const publishJob = async (id) => (await client.patch(`${companyJob(id)}/publish`)).data
export const closeJob = async (id) => (await client.patch(`${companyJob(id)}/close`)).data
export const changeVacancies = async (id, vacancies) =>
  (await client.patch(`${companyJob(id)}/vacancies`, { vacancies: Number(vacancies) })).data

// Student: open jobs, each with this student's eligibility.
export const getOpenJobs = async () => (await client.get('/jobs')).data
export const getOpenJob = async (id) => (await client.get(`/jobs/${encodeURIComponent(id)}`)).data

// TPO: jobs of every company, read only.
export const getAllJobs = async () => (await client.get('/tpo/jobs')).data
