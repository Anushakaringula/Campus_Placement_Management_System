import { useCallback } from 'react'
import { Navigate, useNavigate, useParams } from 'react-router'
import toast from 'react-hot-toast'
import { getCompanyJob, updateJob } from '../../api/jobs'
import AsyncContent from '../../components/AsyncContent'
import Card from '../../components/Card'
import PageHeader from '../../components/PageHeader'
import { useFetch } from '../../hooks/useFetch'
import JobForm from './JobForm'

export default function EditJobPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const request = useFetch(useCallback(() => getCompanyJob(id), [id]))
  const detailsPath = `/company/jobs/${id}`

  const save = async (form) => {
    await updateJob(id, form)
    toast.success('Draft updated')
    navigate(detailsPath, { replace: true })
  }

  return (
    <AsyncContent request={request} label="Loading job">
      {(job) =>
        job.status === 'DRAFT' ? (
          <>
            <PageHeader title="Edit draft job" description={job.title} />
            <Card className="max-w-3xl">
              <JobForm job={job} onSave={save} cancelTo={detailsPath} />
            </Card>
          </>
        ) : (
          <Navigate to={detailsPath} replace />
        )
      }
    </AsyncContent>
  )
}
