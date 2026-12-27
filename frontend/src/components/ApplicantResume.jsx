import ResumeActions from './ResumeActions'
import ResumeLink from './ResumeLink'

/** An uploaded resume, a link from an older application, or nothing. */
export default function ApplicantResume({ applicant, path }) {
  if (applicant.resumeFileName) {
    return (
      <ResumeActions path={path} fileName={applicant.resumeFileName} label={`resume of ${applicant.studentName}`} />
    )
  }
  return <ResumeLink url={applicant.resumeUrl} />
}
