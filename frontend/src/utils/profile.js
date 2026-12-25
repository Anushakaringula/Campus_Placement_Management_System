const PROFILE_FIELDS = [
  ['rollNumber', 'Roll number'],
  ['branch', 'Branch'],
  ['graduationYear', 'Graduation year'],
  ['cgpa', 'CGPA'],
  ['phoneNumber', 'Phone number'],
]

/** Completion is counted from saved fields only; `profile` is null when none exists. */
export function getProfileCompletion(profile) {
  const missing = PROFILE_FIELDS.filter(([key]) => {
    const value = profile?.[key]
    return value === null || value === undefined || value === ''
  }).map(([, label]) => label)

  const total = PROFILE_FIELDS.length
  const completed = total - missing.length
  return { total, completed, missing, percent: Math.round((completed / total) * 100) }
}

export const formatCgpa = (cgpa) => (cgpa == null ? 'Not provided' : Number(cgpa).toFixed(2))
