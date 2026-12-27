import client from './client'

const job = (jobId) => `/company/jobs/${encodeURIComponent(jobId)}/rounds`
const round = (jobId, roundId) => `${job(jobId)}/${encodeURIComponent(roundId)}`

const toRequest = (form) => ({
  type: form.type,
  name: form.name.trim(),
  mandatory: form.mandatory === 'true',
  instructions: form.instructions.trim() || null,
  // Sent exactly as typed. The backend reads it as India time.
  scheduledAt: form.scheduledAt || null,
  mode: form.mode || null,
  // Only one of these fields is visible, so ignore anything typed in the other.
  venue: form.mode === 'OFFLINE' ? form.venue.trim() : null,
  meetingLink: form.mode === 'ONLINE' ? form.meetingLink.trim() : null,
})

// Company: rounds of its own jobs only. Every change returns the whole process.
export const getRecruitment = async (jobId) => (await client.get(job(jobId))).data
export const addRound = async (jobId, form) => (await client.post(job(jobId), toRequest(form))).data
export const updateRound = async (jobId, roundId, form) => (await client.put(round(jobId, roundId), toRequest(form))).data
export const deleteRound = async (jobId, roundId) => (await client.delete(round(jobId, roundId))).data
export const reorderRounds = async (jobId, roundIds) => (await client.patch(`${job(jobId)}/order`, { roundIds })).data
export const openRound = async (jobId, roundId) => (await client.patch(`${round(jobId, roundId)}/open`)).data
export const publishRound = async (jobId, roundId) => (await client.patch(`${round(jobId, roundId)}/publish`)).data
export const getRoundCandidates = async (jobId, roundId) => (await client.get(`${round(jobId, roundId)}/candidates`)).data
/** results: [{ applicationId, status, feedback, version }]. All of them are saved, or none. */
export const saveRoundResults = async (jobId, roundId, results) =>
  (await client.patch(`${round(jobId, roundId)}/results`, { results })).data

/** The candidates read the reason. A mandatory round is always replaced. */
export const cancelRound = async (jobId, roundId, { reason, replace }) =>
  (await client.patch(`${round(jobId, roundId)}/cancel`, { reason: reason.trim(), replace: replace === 'true' })).data
/** Changes one published result. Returns all candidates of the round. */
export const correctResult = async (jobId, roundId, { applicationId, version }, { status, reason }) =>
  (
    await client.patch(`${round(jobId, roundId)}/results/${encodeURIComponent(applicationId)}/correct`, {
      status,
      reason: reason.trim(),
      version,
    })
  ).data

// Student: published facts only. Empty for a job without rounds.
export const getMyRounds = async (applicationId) =>
  (await client.get(`/students/me/applications/${encodeURIComponent(applicationId)}/rounds`)).data

// TPO: read only.
export const getAllRecruitment = async () => (await client.get('/tpo/recruitment')).data
export const getJobRecruitment = async (jobId) =>
  (await client.get(`/tpo/recruitment/${encodeURIComponent(jobId)}`)).data
