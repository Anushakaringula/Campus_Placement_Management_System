import { useCallback } from 'react'
import { useParams } from 'react-router'
import { getApplication } from '../../api/applications'
import { tpoResumePath } from '../../api/resumes'
import ApplicantDetails from '../../components/ApplicantDetails'
import AsyncContent from '../../components/AsyncContent'
import PageHeader from '../../components/PageHeader'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'

export default function ApplicationDetailsPage() {
  const { id } = useParams()
  const request = useFetch(useCallback(() => getApplication(id), [id]))

  return (
    <>
      <TextLink to="/tpo/applications" className="mb-4 inline-block text-sm">
        Back to placement tracking
      </TextLink>
      <AsyncContent request={request} label="Loading application">
        {(applicant) => (
          <>
            <PageHeader title={applicant.studentName} description={`${applicant.jobTitle}, ${applicant.companyName}`} />
            <ApplicantDetails applicant={applicant} resumePath={tpoResumePath(id)} />
          </>
        )}
      </AsyncContent>
    </>
  )
}
