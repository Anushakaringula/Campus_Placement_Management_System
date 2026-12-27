import client from './client'

const mine = (id) => `/students/me/offers/${encodeURIComponent(id)}`
const company = (id) => `/company/offers/${encodeURIComponent(id)}`
const ofApplication = (applicationId) => `/company/applications/${encodeURIComponent(applicationId)}/offers`

// Student: own offers only.
export const getMyOffers = async () => (await client.get('/students/me/offers')).data
export const getMyOffer = async (id) => (await client.get(mine(id))).data
export const acceptOffer = async (id) => (await client.patch(`${mine(id)}/accept`)).data
export const declineOffer = async (id, { reason }) =>
  (await client.patch(`${mine(id)}/decline`, { reason: reason.trim() || null })).data

// Company: offers for its own jobs only.
export const getCompanyOffers = async () => (await client.get('/company/offers')).data
export const getCompanyOffer = async (id) => (await client.get(company(id))).data
export const getApplicationOffers = async (applicationId) => (await client.get(ofApplication(applicationId))).data
export const releaseOffer = async (applicationId, form) =>
  (
    await client.post(ofApplication(applicationId), {
      jobTitle: form.jobTitle.trim(),
      // Sent as text, so no digit is lost. The backend reads it as a decimal number.
      annualCompensation: form.annualCompensation.trim(),
      employmentType: form.employmentType,
      workLocation: form.workLocation.trim(),
      joiningDate: form.joiningDate,
      // Sent exactly as typed. The backend reads it as India time.
      acceptanceDeadline: form.acceptanceDeadline,
      additionalInstructions: form.additionalInstructions.trim() || null,
    })
  ).data
export const revokeOffer = async (id, { reason }) => (await client.patch(`${company(id)}/revoke`, { reason: reason.trim() })).data

// TPO: read only. `filters` can contain empty values, which are not sent. `page` starts at 0.
export const searchOffers = async (filters) => {
  const params = Object.fromEntries(Object.entries(filters).filter(([, value]) => value !== '' && value != null))
  return (await client.get('/tpo/offers', { params })).data
}
export const getOfferSummary = async () => (await client.get('/tpo/offers/summary')).data
export const getOffer = async (id) => (await client.get(`/tpo/offers/${encodeURIComponent(id)}`)).data
