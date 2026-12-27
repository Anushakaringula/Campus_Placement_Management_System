import TextLink from '../../components/TextLink'
import { isVerificationMet } from '../../utils/eligibility'

export default function EligibilityReasons({ eligibility }) {
  if (eligibility.eligible) return null
  const missing = eligibility.criteria.some((criterion) => !criterion.passed && criterion.actual === null)
  const verified = isVerificationMet(eligibility.criteria)
  return (
    <div className="text-sm text-slate-700">
      <ul className="list-disc space-y-1 pl-5">
        {eligibility.reasons.map((reason) => (
          <li key={reason}>{reason}</li>
        ))}
      </ul>
      {!eligibility.profileComplete && (
        <TextLink to="/student/profile" className="mt-2 inline-block">
          Complete your profile
        </TextLink>
      )}
      {eligibility.policyRestricted && (
        <TextLink to="/student/placement-policy" className="mt-2 inline-block">
          View the placement policy
        </TextLink>
      )}
      {verified && !eligibility.policyRestricted && missing && (
        <TextLink to="/student/profile" className="mt-2 inline-block">
          Add missing details
        </TextLink>
      )}
      {eligibility.profileComplete && !verified && !eligibility.policyRestricted && (
        <TextLink to="/student/profile" className="mt-2 inline-block">
          View verification status
        </TextLink>
      )}
    </div>
  )
}
