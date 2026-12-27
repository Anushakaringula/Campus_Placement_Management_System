import TextLink from '../../components/TextLink'
import VerificationBadge from '../../components/VerificationBadge'
import { formatTimestampDate } from '../../utils/format'

/** Tells the student where the review stands and what to do next. */
export default function VerificationNotice({ profile }) {
  const { verificationStatus: status, rejectionReason, reviewedAt } = profile

  return (
    <div className="space-y-2 text-sm text-slate-700">
      <VerificationBadge status={status} />
      {status === 'PENDING' && (
        <p>
          The placement office has to review your academic details. Whether you can apply for jobs before that depends on
          the <TextLink to="/student/placement-policy">placement policy</TextLink>. Applications you already sent are not
          affected.
        </p>
      )}
      {status === 'VERIFIED' && (
        <p>
          Reviewed on {formatTimestampDate(reviewedAt)}. Your academic details are locked. To correct them, ask the
          placement office to return your profile. You can still add missing ones, but they need a new review.
        </p>
      )}
      {status === 'REJECTED' && (
        <>
          <p>The placement office returned your profile. Correct it and submit it again.</p>
          <p className="break-words">
            <span className="font-medium text-slate-900">Reason:</span> {rejectionReason}
          </p>
        </>
      )}
    </div>
  )
}
