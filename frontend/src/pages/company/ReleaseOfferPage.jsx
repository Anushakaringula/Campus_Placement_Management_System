import { useCallback } from 'react'
import { Navigate, useNavigate, useParams } from 'react-router'
import toast from 'react-hot-toast'
import { getCompanyApplication } from '../../api/applications'
import { getCompanyJob } from '../../api/jobs'
import { releaseOffer } from '../../api/offers'
import AsyncContent from '../../components/AsyncContent'
import Card from '../../components/Card'
import PageHeader from '../../components/PageHeader'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'
import { canReleaseOffer } from '../../utils/offers'
import OfferForm from './OfferForm'

export default function ReleaseOfferPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const request = useFetch(
    useCallback(async () => {
      const applicant = await getCompanyApplication(id)
      return { applicant, job: await getCompanyJob(applicant.jobId) }
    }, [id]),
  )
  const applicantPath = `/company/applications/${id}`

  const save = async (form) => {
    const offer = await releaseOffer(id, form)
    toast.success('Offer released')
    navigate(`/company/offers/${offer.id}`, { replace: true })
  }

  return (
    <AsyncContent request={request} label="Loading applicant">
      {({ applicant, job }) =>
        canReleaseOffer(applicant) ? (
          <>
            <PageHeader title="Release offer" description={`${applicant.studentName}, ${applicant.jobTitle}`} />
            <Card className="max-w-4xl">
              {job.vacancies == null || job.placesUsed >= job.vacancies ? (
                <>
                  <p className="mb-3 text-sm text-slate-700">
                    {job.vacancies == null
                      ? 'Set the number of vacancies of this job before you release an offer.'
                      : `All places of this job are used: ${job.placesUsed} of ${job.vacancies}.`}
                  </p>
                  <TextLink to={`/company/jobs/${job.id}`}>Open the job to change its vacancies</TextLink>
                </>
              ) : (
                <>
                  <p className="mb-5 text-sm text-slate-600">
                    {job.placesUsed} of {job.vacancies} places used
                  </p>
                  <OfferForm job={job} onSave={save} cancelTo={applicantPath} />
                </>
              )}
            </Card>
          </>
        ) : (
          <Navigate to={applicantPath} replace />
        )
      }
    </AsyncContent>
  )
}
