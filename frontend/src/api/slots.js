import client from './client'

const slot = (id) => `/tpo/slots/${encodeURIComponent(id)}`

const toRequest = ({ date, startAt, endAt, notes }) => ({
  // Sent without a zone. The backend reads it as India time.
  startAt: `${date}T${startAt}`,
  endAt: `${date}T${endAt}`,
  notes: notes.trim() || null,
})

// TPO: the whole schedule.
export const getSlots = async () => (await client.get('/tpo/slots')).data
export const getSlot = async (id) => (await client.get(slot(id))).data
export const createSlot = async (form) => (await client.post('/tpo/slots', toRequest(form))).data
export const updateSlot = async (id, form) => (await client.put(slot(id), toRequest(form))).data
export const blockSlot = async (id, { reason }) => (await client.patch(`${slot(id)}/block`, { reason: reason.trim() })).data
export const unblockSlot = async (id) => (await client.patch(`${slot(id)}/unblock`)).data

// Company: only slots it can still request, without any details about other companies.
export const getAvailableSlots = async () => (await client.get('/company/slots/available')).data
