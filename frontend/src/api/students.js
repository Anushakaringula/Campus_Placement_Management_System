import client from './client'

// The backend takes the profile owner from the token, so no user ID is ever sent.
const toRequest = (form) => ({
  rollNumber: form.rollNumber.trim(),
  branch: form.branch.trim(),
  graduationYear: Number(form.graduationYear),
  cgpa: Number(form.cgpa),
  // The backend accepts null or exactly 10 digits, but not an empty string.
  phoneNumber: form.phoneNumber.trim() || null,
})

/** Resolves to null when the student has not created a profile yet. */
export async function getMyProfile() {
  try {
    return (await client.get('/students/me')).data
  } catch (error) {
    if (error.response?.status === 404) return null
    throw error
  }
}

export const createMyProfile = async (form) =>
  (await client.post('/students/me', toRequest(form))).data

export const updateMyProfile = async (form) =>
  (await client.put('/students/me', toRequest(form))).data

/** TPO only. */
export const getAllStudents = async () => (await client.get('/students')).data
export const getStudent = async (id) => (await client.get(`/tpo/students/${encodeURIComponent(id)}`)).data

/**
 * Sends back the details that were on screen. The backend refuses with a 409 if
 * the student has changed any of them since.
 */
export const verifyStudent = async ({ id, rollNumber, branch, graduationYear, cgpa }) =>
  (await client.patch(`/tpo/students/${id}/verify`, { rollNumber, branch, graduationYear, cgpa })).data

export const rejectStudent = async (id, reason) =>
  (await client.patch(`/tpo/students/${id}/reject`, { reason: reason.trim() })).data
