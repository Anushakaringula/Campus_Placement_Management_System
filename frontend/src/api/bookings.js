import client from './client'

const tpo = (id) => `/tpo/booking-requests/${encodeURIComponent(id)}`
const company = (id) => `/company/booking-requests/${encodeURIComponent(id)}`

// Company: its own requests. The backend takes the company from the token.
export const getMyBookings = async () => (await client.get('/company/booking-requests')).data
export const getMyBooking = async (id) => (await client.get(company(id))).data
export const requestBooking = async (slotId, form) =>
  (
    await client.post('/company/booking-requests', {
      slotId: Number(slotId),
      driveTitle: form.driveTitle.trim(),
      mode: form.mode,
      expectedParticipants: Number(form.expectedParticipants),
      registrationDeadline: form.registrationDeadline,
      recruitmentRounds: form.recruitmentRounds.trim(),
      infrastructureRequirements: form.infrastructureRequirements.trim() || null,
      additionalNotes: form.additionalNotes.trim() || null,
    })
  ).data
export const cancelBooking = async (id) => (await client.patch(`${company(id)}/cancel`)).data

// TPO: reviews requests from every company.
export const getAllBookings = async () => (await client.get('/tpo/booking-requests')).data
export const getBooking = async (id) => (await client.get(tpo(id))).data
export const approveBooking = async (id, { registrationDeadline, venue }) =>
  (await client.patch(`${tpo(id)}/approve`, { registrationDeadline, venue: venue.trim() || null })).data
export const rejectBooking = async (id, { reason }) =>
  (await client.patch(`${tpo(id)}/reject`, { reason: reason.trim() })).data
