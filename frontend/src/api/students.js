import client from './client'

const numberOrNull = (value) => (value.trim() ? Number(value) : null)

// The backend takes the profile owner from the token, so no user ID is ever sent.
const toRequest = (form) => ({
  rollNumber: form.rollNumber.trim(),
  branch: form.branch.trim(),
  graduationYear: Number(form.graduationYear),
  cgpa: Number(form.cgpa),
  degree: form.degree || null,
  tenthPercentage: numberOrNull(form.tenthPercentage),
  preDegreeQualification: form.preDegreeQualification || null,
  preDegreePercentage: numberOrNull(form.preDegreePercentage),
  activeBacklogs: numberOrNull(form.activeBacklogs),
  totalBacklogs: numberOrNull(form.totalBacklogs),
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

export const createMyProfile = async (form) => (await client.post('/students/me', toRequest(form))).data

export const updateMyProfile = async (form) => (await client.put('/students/me', toRequest(form))).data

/** Replaces the whole list. It never changes the verification. */
export const updateMySkills = async (skills) => (await client.put('/students/me/skills', { skills })).data

/** TPO only. */
export const getAllStudents = async () => (await client.get('/students')).data
export const getStudent = async (id) => (await client.get(`/tpo/students/${encodeURIComponent(id)}`)).data

/**
 * Sends back the details that were on screen. The backend refuses with a 409 if
 * the student has changed any of them since.
 */
export const verifyStudent = async (student) =>
  (
    await client.patch(`/tpo/students/${student.id}/verify`, {
      rollNumber: student.rollNumber,
      branch: student.branch,
      graduationYear: student.graduationYear,
      cgpa: student.cgpa,
      degree: student.degree,
      tenthPercentage: student.tenthPercentage,
      preDegreeQualification: student.preDegreeQualification,
      preDegreePercentage: student.preDegreePercentage,
      activeBacklogs: student.activeBacklogs,
      totalBacklogs: student.totalBacklogs,
    })
  ).data

export const rejectStudent = async (id, reason) =>
  (await client.patch(`/tpo/students/${id}/reject`, { reason: reason.trim() })).data
