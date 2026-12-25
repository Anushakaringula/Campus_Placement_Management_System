import { formatTimestampDate } from '../utils/format'
import { formatCgpa } from '../utils/profile'
import ApplicationProgress from './ApplicationProgress'
import ApplicationStatusBadge from './ApplicationStatusBadge'
import Card from './Card'
import DetailList from './DetailList'
import ResumeLink from './ResumeLink'

/** Shared by the company and TPO details pages. Children appear under the progress steps. */
export default function ApplicantDetails({ applicant, children }) {
  return (
    <div className="grid items-start gap-5 lg:grid-cols-3">
      <Card title="Progress" action={<ApplicationStatusBadge status={applicant.status} />} className="lg:order-last">
        <ApplicationProgress status={applicant.status} />
        {children}
      </Card>
      <div className="space-y-5 lg:col-span-2">
        <Card title="Student">
          <DetailList
            items={[
              ['Name', applicant.studentName],
              ['Email', applicant.email],
              ['Roll number', applicant.rollNumber],
              ['Branch', applicant.branch],
              ['CGPA', formatCgpa(applicant.cgpa)],
              ['Graduation year', applicant.graduationYear],
            ]}
          />
        </Card>
        <Card title="Application">
          <DetailList
            items={[
              ['Job', applicant.jobTitle],
              ['Company', applicant.companyName],
              ['Applied on', formatTimestampDate(applicant.appliedAt)],
              ['Resume', applicant.resumeUrl && <ResumeLink url={applicant.resumeUrl} />],
            ]}
          />
        </Card>
      </div>
    </div>
  )
}
