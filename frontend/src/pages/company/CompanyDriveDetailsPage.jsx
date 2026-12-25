import { useCallback } from 'react'
import { useParams } from 'react-router'
import { getCompanyDrive } from '../../api/drives'
import AsyncContent from '../../components/AsyncContent'
import DriveDetails from '../../components/DriveDetails'
import DriveJobs from '../../components/DriveJobs'
import PageHeader from '../../components/PageHeader'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'
import { formatDrivePeriod } from '../../utils/format'

export default function CompanyDriveDetailsPage() {
  const { id } = useParams()
  const request = useFetch(useCallback(() => getCompanyDrive(id), [id]))

  return (
    <>
      <TextLink to="/company/drives" className="mb-4 inline-block text-sm">
        Back to my placement drives
      </TextLink>
      <AsyncContent request={request} label="Loading placement drive">
        {({ drive, jobs }) => (
          <>
            <PageHeader title={drive.title ?? 'Placement drive'} description={formatDrivePeriod(drive)} />
            <div className="max-w-4xl space-y-5">
              <DriveDetails drive={drive} />
              <DriveJobs
                jobs={jobs}
                emptyDescription="Choose this drive when you create or edit a draft job."
                renderTitle={(job) => <TextLink to={`/company/jobs/${job.id}`}>{job.title}</TextLink>}
              />
            </div>
          </>
        )}
      </AsyncContent>
    </>
  )
}
