import client from './client'

const tpoDrive = (id) => `/tpo/drives/${encodeURIComponent(id)}`

const toRequest = (form) => ({
  title: form.title.trim() || null,
  registrationDeadline: form.registrationDeadline,
  mode: form.mode,
  // The venue field is hidden for online drives, so ignore anything typed earlier.
  venue: form.mode === 'ONLINE' ? null : form.venue.trim() || null,
})

// TPO. The company and slot are sent only when creating. rescheduleDrive() changes the slot later.
export const getAllDrives = async () => (await client.get('/tpo/drives')).data
export const getDrive = async (id) => (await client.get(tpoDrive(id))).data
export const createDrive = async (form) =>
  (await client.post('/tpo/drives', {
    companyId: Number(form.companyId),
    slotId: Number(form.slotId),
    ...toRequest(form),
  })).data
export const updateDrive = async (id, form) => (await client.put(tpoDrive(id), toRequest(form))).data
export const rescheduleDrive = async (id, { slotId, registrationDeadline }) =>
  (await client.patch(`${tpoDrive(id)}/reschedule`, { slotId: Number(slotId), registrationDeadline })).data
export const startDrive = async (id) => (await client.patch(`${tpoDrive(id)}/start`)).data
export const completeDrive = async (id) => (await client.patch(`${tpoDrive(id)}/complete`)).data
export const cancelDrive = async (id) => (await client.patch(`${tpoDrive(id)}/cancel`)).data

// Company: its own drives only, read only.
export const getCompanyDrives = async () => (await client.get('/company/drives')).data
export const getCompanyDrive = async (id) => (await client.get(`/company/drives/${encodeURIComponent(id)}`)).data

// Student: scheduled and ongoing drives, with eligibility for each job.
export const getOpenDrives = async () => (await client.get('/drives')).data
export const getOpenDrive = async (id) => (await client.get(`/drives/${encodeURIComponent(id)}`)).data
