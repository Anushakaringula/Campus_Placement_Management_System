import { useCallback } from 'react'
import { Navigate, useNavigate, useParams } from 'react-router'
import toast from 'react-hot-toast'
import { getCompanyInterview, rescheduleInterview } from '../../api/interviews'
import AsyncContent from '../../components/AsyncContent'
import Card from '../../components/Card'
import PageHeader from '../../components/PageHeader'
import { useFetch } from '../../hooks/useFetch'
import InterviewForm from './InterviewForm'

export default function RescheduleInterviewPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const request = useFetch(useCallback(() => getCompanyInterview(id), [id]))

  return (
    <AsyncContent request={request} label="Loading interview">
      {(interview) => {
        const applicantPath = `/company/applications/${interview.applicationId}`
        if (interview.status !== 'SCHEDULED') return <Navigate to={applicantPath} replace />

        const save = async (form) => {
          await rescheduleInterview(id, form)
          toast.success('Interview updated')
          navigate(applicantPath, { replace: true })
        }

        return (
          <>
            <PageHeader title="Reschedule interview" description={`${interview.studentName}, ${interview.jobTitle}`} />
            <Card className="max-w-3xl">
              <InterviewForm interview={interview} onSave={save} cancelTo={applicantPath} />
            </Card>
          </>
        )
      }}
    </AsyncContent>
  )
}
