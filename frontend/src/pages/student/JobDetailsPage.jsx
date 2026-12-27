import { useCallback } from 'react'
import { useParams } from 'react-router'
import { getOpenJob } from '../../api/jobs'
import ApplicationStatusBadge from '../../components/ApplicationStatusBadge'
import AsyncContent from '../../components/AsyncContent'
import Card from '../../components/Card'
import EmptyState from '../../components/EmptyState'
import JobDetails from '../../components/JobDetails'
import PageHeader from '../../components/PageHeader'
import TextLink from '../../components/TextLink'
import { SearchX } from 'lucide-react'
import { useFetch } from '../../hooks/useFetch'
import { hasEnded } from '../../utils/drives'
import ApplyForm from './ApplyForm'
import EligibilityBreakdown from './EligibilityBreakdown'
import EligibilityBadge from './EligibilityBadge'
import EligibilityReasons from './EligibilityReasons'

export default function JobDetailsPage() {
  const { id } = useParams()
  const request = useFetch(useCallback(() => getOpenJob(id), [id]))

  return (
    <>
      <TextLink to="/student/jobs" className="mb-4 inline-block text-sm">
        Back to available jobs
      </TextLink>
      {request.error?.response?.status === 404 ? (
        <Card>
          <EmptyState icon={SearchX} title="This job is not available" description="It may have closed or passed its deadline." />
        </Card>
      ) : (
        <AsyncContent request={request} label="Loading job">
          {(job) => (
            <>
              <PageHeader title={job.title} description={job.companyName} />
              <div className="grid items-start gap-5 lg:grid-cols-3">
                {job.applicationStatus ? (
                  <Card
                    title="Your application"
                    action={<ApplicationStatusBadge status={job.applicationStatus} />}
                    className="lg:order-last"
                  >
                    <p className="text-sm text-slate-700">You have already applied for this job.</p>
                    <TextLink to={`/student/applications/${job.applicationId}`} className="mt-3 inline-block text-sm">
                      View application
                    </TextLink>
                  </Card>
                ) : (
                  <Card
                    title="Your eligibility"
                    action={<EligibilityBadge eligibility={job.eligibility} />}
                    className="lg:order-last"
                  >
                    {job.eligibility.eligible ? (
                      <>
                        <p className="text-sm text-slate-700">You meet the requirements for this job.</p>
                        <ApplyForm
                          job={job}
                          onApplied={({ id: applicationId, status }) =>
                            request.setData({ ...job, applicationId, applicationStatus: status })
                          }
                          onFailed={request.reload}
                        />
                      </>
                    ) : (
                      <EligibilityReasons eligibility={job.eligibility} />
                    )}
                    <EligibilityBreakdown criteria={job.eligibility.criteria} />
                  </Card>
                )}
                <div className="space-y-5 lg:col-span-2">
                  {/* Students cannot open a drive that has ended. */}
                  <JobDetails job={job} drivesPath={job.drive && hasEnded(job.drive) ? null : '/student/drives'} />
                </div>
              </div>
            </>
          )}
        </AsyncContent>
      )}
    </>
  )
}
