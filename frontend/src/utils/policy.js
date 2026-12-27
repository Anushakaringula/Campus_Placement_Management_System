import { formatSalary } from './format'

export const PLACEMENT_STARTS = {
  SELECTION: 'Final selection by a company',
  OFFER_ACCEPTANCE: 'Acceptance of an offer',
}

export const PLACED_STUDENT_RULES = {
  NO_JOBS: 'No more jobs',
  DREAM_JOBS: 'Dream jobs only',
  ANY_JOB: 'Any job',
}

/** What makes a job a dream job. Null if the policy has no dream jobs. */
export function dreamCondition({ placedStudents, dreamMinimumSalary, dreamMinimumIncrease }) {
  if (placedStudents !== 'DREAM_JOBS') return null
  return [
    dreamMinimumSalary != null && `pays at least ${formatSalary(dreamMinimumSalary)}`,
    dreamMinimumIncrease != null && `pays at least ${Number(dreamMinimumIncrease)}% more than the best accepted package`,
  ]
    .filter(Boolean)
    .join(', and ')
}

/** [label, text] pairs for a DetailList. The confirmation compares two of these lists. */
export function policySettings(policy) {
  const dream = dreamCondition(policy)
  return [
    ['A student counts as placed from', PLACEMENT_STARTS[policy.placementStartsAt]],
    ['Placed students can apply for', PLACED_STUDENT_RULES[policy.placedStudents]],
    ['A dream job', dream ?? 'Not used'],
    ['Accepted offers per student', policy.maximumAcceptedOffers == null ? 'No limit' : `At most ${policy.maximumAcceptedOffers}`],
    ['Verified profile', policy.verificationRequired ? 'Required to apply' : 'Not required to apply'],
    ['Batches that can apply', policy.graduationYears.length === 0 ? 'Every batch' : policy.graduationYears.join(', ')],
  ]
}

/** [label, before, after] for each setting that differs. */
export function policyChanges(before, after) {
  const old = Object.fromEntries(policySettings(before))
  return policySettings(after)
    .filter(([label, text]) => old[label] !== text)
    .map(([label, text]) => [label, old[label], text])
}

/** Form fields hold text. */
export const toPolicyForm = (policy) => ({
  placementStartsAt: policy.placementStartsAt,
  placedStudents: policy.placedStudents,
  maximumAcceptedOffers: String(policy.maximumAcceptedOffers ?? ''),
  dreamMinimumSalary: String(policy.dreamMinimumSalary ?? ''),
  dreamMinimumIncrease: String(policy.dreamMinimumIncrease ?? ''),
  verificationRequired: String(policy.verificationRequired),
  graduationYears: policy.graduationYears.map(String),
})

/** Hidden dream conditions are left out, so they cannot be saved by accident. */
export function toPolicyRequest(form, version) {
  const dream = form.placedStudents === 'DREAM_JOBS'
  const number = (text) => (text.trim() ? Number(text) : null)
  return {
    version,
    placementStartsAt: form.placementStartsAt,
    placedStudents: form.placedStudents,
    maximumAcceptedOffers: number(form.maximumAcceptedOffers),
    dreamMinimumSalary: dream ? number(form.dreamMinimumSalary) : null,
    dreamMinimumIncrease: dream ? number(form.dreamMinimumIncrease) : null,
    verificationRequired: form.verificationRequired === 'true',
    graduationYears: form.graduationYears.map(Number).sort(),
  }
}

/** What the policy means for one student right now, in sentences. */
export function policyMeaning({ policy, standing, placed, acceptanceProblem }) {
  const { placementStartsAt, placedStudents, verificationRequired, graduationYears } = policy
  const sentences = []

  if (!placed && standing.selections > 0) {
    sentences.push('A company selected you, but you have not accepted an offer. So you do not count as placed yet.')
  } else if (!placed) {
    sentences.push('You are not placed yet, so the rules for placed students do not affect you now.')
  } else {
    sentences.push(
      placementStartsAt === 'SELECTION'
        ? 'You count as placed, because a company selected you. Declining an offer does not change that.'
        : 'You count as placed, because you accepted an offer.',
    )
    // At the maximum no job is open, whatever the other rule says.
    if (!acceptanceProblem || placedStudents === 'NO_JOBS') {
      sentences.push(
        {
          NO_JOBS: 'You cannot apply for more jobs.',
          DREAM_JOBS: `You can still apply for dream jobs. A dream job ${dreamCondition(policy)}.`,
          ANY_JOB: 'You can still apply for any job.',
        }[placedStudents],
      )
    }
  }
  if (acceptanceProblem) sentences.push(`${acceptanceProblem}. You also cannot apply for more jobs.`)
  if (graduationYears.length > 0) sentences.push(`Only ${graduationYears.join(', ')} graduates can apply now.`)
  sentences.push(
    verificationRequired
      ? 'The placement office must verify your profile before you can apply.'
      : 'You can apply while your profile is waiting for its review, but not after it was returned for correction.',
  )
  return sentences
}
