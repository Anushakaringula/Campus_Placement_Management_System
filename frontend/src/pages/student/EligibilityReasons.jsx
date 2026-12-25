import TextLink from '../../components/TextLink'

export default function EligibilityReasons({ eligibility }) {
  if (eligibility.eligible) return null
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
      {eligibility.profileComplete && !eligibility.profileVerified && !eligibility.placed && (
        <TextLink to="/student/profile" className="mt-2 inline-block">
          View verification status
        </TextLink>
      )}
    </div>
  )
}
