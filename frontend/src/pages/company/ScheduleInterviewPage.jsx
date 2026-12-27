import { useCallback } from 'react'
import { Navigate, useNavigate, useParams, useSearchParams } from 'react-router'
import toast from 'react-hot-toast'
import { getCompanyApplication } from '../../api/applications'
import { scheduleInterview } from '../../api/interviews'
import AsyncContent from '../../components/AsyncContent'
import Card from '../../components/Card'
import PageHeader from '../../components/PageHeader'
import { useFetch } from '../../hooks/useFetch'
import InterviewForm from './InterviewForm'

export default function ScheduleInterviewPage() {
  const { id } = useParams()
  const [params] = useSearchParams()
  const navigate = useNavigate()
  const request = useFetch(useCallback(() => getCompanyApplication(id), [id]))
  const applicantPath = `/company/applications/${id}`

  const save = async (form) => {
    await scheduleInterview(id, form)
    toast.success('Interview scheduled')
    navigate(applicantPath, { replace: true })
  }

  return (
    <AsyncContent request={request} label="Loading applicant">
      {(applicant) =>
        applicant.status === 'SHORTLISTED' ? (
          <>
            <PageHeader title="Schedule interview" description={`${applicant.studentName}, ${applicant.jobTitle}`} />
            <Card className="max-w-4xl">
              <InterviewForm roundName={params.get('round') ?? ''} onSave={save} cancelTo={applicantPath} />
            </Card>
          </>
        ) : (
          <Navigate to={applicantPath} replace />
        )
      }
    </AsyncContent>
  )
}
