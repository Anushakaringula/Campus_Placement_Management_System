/** The policy decides whether a profile must be verified, so the profile's own status is not enough. */
export const isVerificationMet = (criteria) => criteria.find(({ rule }) => rule === 'VERIFICATION').passed

/**
 * The policy reasons, if they are the same for every open job, so that they are shown once above the list.
 * Null if they differ, or if some jobs are still possible.
 */
export function sharedRestriction(jobs) {
  const others = jobs.filter((job) => !job.applicationStatus)
  if (others.length < 2 || !others.every((job) => job.eligibility.policyRestricted)) return null
  const reasons = others.map((job) => job.eligibility.reasons.join('\n'))
  return reasons.every((text) => text === reasons[0]) ? others[0].eligibility : null
}
