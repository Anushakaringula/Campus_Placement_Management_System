import { formatTimestampDate } from '../utils/format'
import { OFFER_STATUSES } from '../utils/offers'
import { academicItems } from '../utils/profile'
import { hasResume } from '../utils/applications'
import ApplicantResume from './ApplicantResume'
import ApplicationProgress from './ApplicationProgress'
import ApplicationStatusBadge from './ApplicationStatusBadge'
import Card from './Card'
import DetailList from './DetailList'
import SkillList from './SkillList'

/** Shared by the company and TPO details pages. `resumePath` is where this role loads the resume. Children appear under the progress steps. */
export default function ApplicantDetails({ applicant, resumePath, children }) {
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
              ...academicItems(applicant),
            ]}
          />
        </Card>
        <Card title="Skills" description="Declared by the student, not verified.">
          <SkillList skills={applicant.skills} />
        </Card>
        {applicant.status === 'REJECTED' && (
          <Card title="Rejection" description="The student does not see this.">
            <DetailList
              items={[
                ['Reason', applicant.rejectionReason ?? 'Not recorded'],
                ['Rejected by', applicant.rejectedByName],
                ['Rejected on', applicant.rejectedAt && formatTimestampDate(applicant.rejectedAt)],
              ]}
            />
          </Card>
        )}
        <Card title="Application">
          <DetailList
            items={[
              ['Job', applicant.jobTitle],
              ['Company', applicant.companyName],
              ...(applicant.status === 'SELECTED'
                ? [['Offer', applicant.offerStatus ? OFFER_STATUSES[applicant.offerStatus].label : 'Not released']]
                : []),
              ['Applied on', formatTimestampDate(applicant.appliedAt)],
              ['Resume', hasResume(applicant) && <ApplicantResume applicant={applicant} path={resumePath} />],
            ]}
          />
        </Card>
      </div>
    </div>
  )
}
