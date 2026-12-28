import client from './client'

const company = (id) => `/company/interviews/${encodeURIComponent(id)}`
const forApplication = (id) => `/company/applications/${encodeURIComponent(id)}/interviews`

const toRequest = (form) => ({
  roundName: form.roundName.trim(),
  // Sent exactly as typed. The backend reads it as India time.
  scheduledAt: form.scheduledAt,
  durationMinutes: Number(form.durationMinutes),
  mode: form.mode,
  // Only one of these fields is visible, so ignore anything typed in the other.
  venue: form.mode === 'OFFLINE' ? form.venue.trim() : null,
  meetingLink: form.mode === 'ONLINE' ? form.meetingLink.trim() : null,
})

// Company: interviews of its own applicants only.
export const getCompanyInterviews = async () => (await client.get('/company/interviews')).data
export const getCompanyInterview = async (id) => (await client.get(company(id))).data
export const getApplicationInterviews = async (id) => (await client.get(forApplication(id))).data
export const scheduleInterview = async (applicationId, form) =>
  (await client.post(forApplication(applicationId), toRequest(form))).data
export const rescheduleInterview = async (id, form) => (await client.put(company(id), toRequest(form))).data
export const completeInterview = async (id, feedback) =>
  (await client.patch(`${company(id)}/complete`, { feedback: feedback.trim() || null })).data
export const cancelInterview = async (id) => (await client.patch(`${company(id)}/cancel`)).data

// Student: own interviews. The backend never sends the company's feedback here.
export const getMyInterviews = async () => (await client.get('/students/me/interviews')).data

// TPO: read only.
export const getAllInterviews = async () => (await client.get('/tpo/interviews')).data
