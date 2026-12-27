import { useCallback } from 'react'
import { useParams } from 'react-router'
import { getMyApplication } from '../../api/applications'
import { myResumePath } from '../../api/resumes'
import ApplicationProgress from '../../components/ApplicationProgress'
import ApplicationStatusBadge from '../../components/ApplicationStatusBadge'
import AsyncContent from '../../components/AsyncContent'
import Card from '../../components/Card'
import DetailList from '../../components/DetailList'
import PageHeader from '../../components/PageHeader'
import ResumeActions from '../../components/ResumeActions'
import ResumeLink from '../../components/ResumeLink'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'
import { formatSalary, formatTimestampDate } from '../../utils/format'
import ApplicationInterviews from './ApplicationInterviews'
import RecruitmentTimeline from './RecruitmentTimeline'
import WithdrawButton from './WithdrawButton'

/** The exact version, even if newer ones were uploaded later. */
function SubmittedResume({ application: { resume, resumeUrl } }) {
  if (!resume) return resumeUrl ? <ResumeLink url={resumeUrl} /> : <span className="text-slate-500">Not provided</span>
  return (
    <>
      <p className="mb-1 break-words">
        Version {resume.version}: {resume.fileName}
      </p>
      <ResumeActions path={myResumePath(resume.id)} fileName={resume.fileName} label={`version ${resume.version}`} />
    </>
  )
}

export default function ApplicationDetailsPage() {
  const { id } = useParams()
  const request = useFetch(useCallback(() => getMyApplication(id), [id]))

  return (
    <>
      <TextLink to="/student/applications" className="mb-4 inline-block text-sm">
        Back to my applications
      </TextLink>
      <AsyncContent request={request} label="Loading application">
        {(application) => (
          <>
            <PageHeader title={application.jobTitle} description={application.companyName} />
            <div className="grid items-start gap-5 lg:grid-cols-3">
              <Card
                title="Progress"
                action={<ApplicationStatusBadge status={application.status} />}
                className="lg:order-last"
              >
                <ApplicationProgress status={application.status} />
                {application.status === 'SELECTED' && (
                  <p className="mt-5 text-sm text-slate-600">
                    The company can now release an offer. You answer it under <TextLink to="/student/offers">My offers</TextLink>.
                  </p>
                )}
                <WithdrawButton
                  application={application}
                  className="mt-5 w-full"
                  onDone={request.setData}
                  onFailed={request.reload}
                />
              </Card>
              <div className="space-y-5 lg:col-span-2">
                <Card title="Application details">
                  <DetailList
                    items={[
                      ['Applied on', formatTimestampDate(application.appliedAt)],
                      ['Annual salary', formatSalary(application.salary)],
                      ['Location', application.jobLocation],
                      ['Resume', <SubmittedResume key="resume" application={application} />],
                    ]}
                  />
                </Card>
                {/* The keys reload both after a withdrawal, because it ends them. */}
                <RecruitmentTimeline key={`rounds-${application.status}`} applicationId={application.id} />
                <ApplicationInterviews key={application.status} applicationId={application.id} />
              </div>
            </div>
          </>
        )}
      </AsyncContent>
    </>
  )
}
