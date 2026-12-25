import client from './client'

const mine = (id) => `/students/me/applications/${encodeURIComponent(id)}`
const company = (id) => `/company/applications/${encodeURIComponent(id)}`

// Student. The backend takes the student from the token and re-checks eligibility.
export const applyForJob = async (jobId, resumeUrl) =>
  (await client.post(`/jobs/${encodeURIComponent(jobId)}/apply`, { resumeUrl: resumeUrl.trim() || null })).data
export const getMyApplications = async () => (await client.get('/students/me/applications')).data
export const getMyApplication = async (id) => (await client.get(mine(id))).data
export const withdrawApplication = async (id) => (await client.patch(`${mine(id)}/withdraw`)).data

// Company: applicants for its own jobs only.
export const getCompanyApplications = async () => (await client.get('/company/applications')).data
export const getJobApplications = async (jobId) =>
  (await client.get(`/company/jobs/${encodeURIComponent(jobId)}/applications`)).data
export const getCompanyApplication = async (id) => (await client.get(company(id))).data
export const shortlistApplicant = async (id) => (await client.patch(`${company(id)}/shortlist`)).data
export const selectApplicant = async (id) => (await client.patch(`${company(id)}/select`)).data
export const rejectApplicant = async (id) => (await client.patch(`${company(id)}/reject`)).data

// TPO: read only.
export const getAllApplications = async () => (await client.get('/tpo/applications')).data
export const getApplication = async (id) => (await client.get(`/tpo/applications/${encodeURIComponent(id)}`)).data
