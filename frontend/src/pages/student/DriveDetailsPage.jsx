import { useCallback } from 'react'
import { useParams } from 'react-router'
import { BriefcaseBusiness, SearchX } from 'lucide-react'
import { getOpenDrive } from '../../api/drives'
import AsyncContent from '../../components/AsyncContent'
import Card from '../../components/Card'
import DriveDetails from '../../components/DriveDetails'
import EmptyState from '../../components/EmptyState'
import PageHeader from '../../components/PageHeader'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'
import { formatDrivePeriod } from '../../utils/format'
import JobCard from './JobCard'

export default function DriveDetailsPage() {
  const { id } = useParams()
  const request = useFetch(useCallback(() => getOpenDrive(id), [id]))

  return (
    <>
      <TextLink to="/student/drives" className="mb-4 inline-block text-sm">
        Back to placement drives
      </TextLink>
      {request.error?.response?.status === 404 ? (
        <Card>
          <EmptyState
            icon={SearchX}
            title="This drive is not available"
            description="It may have been completed or cancelled. Your applications are still under My applications."
          />
        </Card>
      ) : (
        <AsyncContent request={request} label="Loading placement drive">
          {({ drive, jobs }) => (
            <>
              <PageHeader title={`${drive.companyName} placement drive`} description={formatDrivePeriod(drive)} />
              <div className="space-y-5">
                <DriveDetails drive={drive} />
                <section className="rounded-lg border border-slate-200 bg-white shadow-xs">
                  <h2 className="border-b border-slate-200 px-5 py-4 text-sm font-semibold text-slate-900">
                    Jobs in this drive
                  </h2>
                  {jobs.length > 0 ? (
                    <ul className="divide-y divide-slate-200">
                      {jobs.map((job) => (
                        <JobCard key={job.id} job={job} />
                      ))}
                    </ul>
                  ) : (
                    <EmptyState
                      icon={BriefcaseBusiness}
                      title="No open jobs in this drive"
                      description="Jobs appear here when the company publishes them."
                    />
                  )}
                </section>
              </div>
            </>
          )}
        </AsyncContent>
      )}
    </>
  )
}
