import { useNavigate } from 'react-router'
import toast from 'react-hot-toast'
import { createJob } from '../../api/jobs'
import Card from '../../components/Card'
import PageHeader from '../../components/PageHeader'
import JobForm from './JobForm'

export default function CreateJobPage() {
  const navigate = useNavigate()

  const save = async (form) => {
    const job = await createJob(form)
    toast.success('Draft saved')
    navigate(`/company/jobs/${job.id}`, { replace: true })
  }

  return (
    <>
      <PageHeader title="Create job" description="This saves a draft. You can review it before publishing." />
      <Card className="max-w-3xl">
        <JobForm onSave={save} cancelTo="/company/jobs" />
      </Card>
    </>
  )
}
