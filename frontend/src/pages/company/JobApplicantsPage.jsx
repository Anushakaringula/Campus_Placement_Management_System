import { useCallback } from 'react'
import { useParams } from 'react-router'
import { getJobApplications } from '../../api/applications'
import { getCompanyJob } from '../../api/jobs'
import PageHeader from '../../components/PageHeader'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'
import ApplicantsList from './ApplicantsList'
import BulkApplicantActions from './BulkApplicantActions'

export default function JobApplicantsPage() {
  const { id } = useParams()
  const job = useFetch(useCallback(() => getCompanyJob(id), [id]))
  const applicants = useFetch(useCallback(() => getJobApplications(id), [id]))

  return (
    <>
      <TextLink to={`/company/jobs/${id}`} className="mb-4 inline-block text-sm">
        Back to job
      </TextLink>
      <PageHeader title="Applicants" description={job.data?.title} />
      <ApplicantsList
        request={applicants}
        renderBulkActions={(chosen, onDone) => (
          <BulkApplicantActions
            jobId={id}
            applicants={chosen}
            onDone={(all) => {
              onDone()
              applicants.setData(all)
            }}
            onFailed={applicants.reload}
          />
        )}
      />
    </>
  )
}
