const PROFILE_FIELDS = [
  ['rollNumber', 'Roll number'],
  // Missing for an older profile whose branch is not a standard one.
  ['branchName', 'Branch from the list'],
  ['graduationYear', 'Graduation year'],
  ['cgpa', 'CGPA'],
  ['degree', 'Degree'],
  ['tenthPercentage', '10th percentage'],
  ['preDegreePercentage', '12th, PUC or Diploma percentage'],
  ['totalBacklogs', 'Backlogs'],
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

export const DEGREES = {
  BTECH: 'B.Tech / B.E.',
  MTECH: 'M.Tech / M.E.',
  BSC: 'B.Sc',
  MSC: 'M.Sc',
  BCA: 'BCA',
  MCA: 'MCA',
  MBA: 'MBA',
  OTHER: 'Other',
}

/** What a student completed between 10th class and the degree. */
export const PRE_DEGREE_QUALIFICATIONS = { TWELFTH: '12th / Intermediate', PUC: 'PUC', DIPLOMA: 'Diploma' }

const percentage = (value) => (value == null ? null : `${Number(value).toFixed(2)}%`)
// Text, because DetailList would show the number 0 as "Not provided".
const count = (value) => (value == null ? null : String(value))

/** [label, value] pairs of everything the TPO verifies except the roll number. For a profile or an applicant. */
export const academicItems = (student) => [
  ['Branch', student.branchName ? `${student.branchName} (${student.branch})` : student.branch],
  ['Degree', DEGREES[student.degree]],
  ['Graduation year', student.graduationYear],
  ['CGPA', formatCgpa(student.cgpa)],
  ['10th percentage', percentage(student.tenthPercentage)],
  [
    student.preDegreeQualification
      ? `${PRE_DEGREE_QUALIFICATIONS[student.preDegreeQualification]} percentage`
      : '12th / PUC / Diploma percentage',
    percentage(student.preDegreePercentage),
  ],
  ['Active backlogs', count(student.activeBacklogs)],
  ['Total backlogs (including cleared)', count(student.totalBacklogs)],
]
