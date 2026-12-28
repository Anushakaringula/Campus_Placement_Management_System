import { useCallback, useState } from 'react'
import { Link, useParams } from 'react-router'
import toast from 'react-hot-toast'
import { Pencil } from 'lucide-react'
import { changeVacancies, closeJob, getCompanyJob, publishJob } from '../../api/jobs'
import AsyncContent from '../../components/AsyncContent'
import Button from '../../components/Button'
import ConfirmDialog from '../../components/ConfirmDialog'
import FormAction from '../../components/FormAction'
import FormAlert from '../../components/FormAlert'
import JobDetails from '../../components/JobDetails'
import JobStatusBadge from '../../components/JobStatusBadge'
import PageHeader from '../../components/PageHeader'
import TextField from '../../components/TextField'
import TextLink from '../../components/TextLink'
import { buttonClass } from '../../components/buttonStyles'
import { useFetch } from '../../hooks/useFetch'
import { getErrorMessage, getFieldErrors } from '../../utils/errors'
import { validateVacancies } from '../../utils/validation'

const ACTIONS = {
  publish: {
    run: publishJob,
    title: 'Publish this job?',
    description: 'Students will see it immediately. You cannot edit a job after publishing it.',
    confirmLabel: 'Publish job',
    success: 'Job published',
  },
  close: {
    run: closeJob,
    title: 'Close this job?',
    description: 'Students will no longer see it. A closed job cannot be published again.',
    confirmLabel: 'Close job',
    success: 'Job closed',
  },
}

export default function CompanyJobDetailsPage() {
  const { id } = useParams()
  const request = useFetch(useCallback(() => getCompanyJob(id), [id]))
  const [pending, setPending] = useState(null)
  const [running, setRunning] = useState(false)
  const [error, setError] = useState('')
  const action = ACTIONS[pending]

  const confirm = async () => {
    setRunning(true)
    setError('')
    try {
      request.setData(await action.run(id))
      toast.success(action.success)
    } catch (failure) {
      const details = Object.values(getFieldErrors(failure))
      setError([getErrorMessage(failure), ...details].join('. '))
    } finally {
      setRunning(false)
      setPending(null)
    }
  }

  return (
    <>
      <TextLink to="/company/jobs" className="mb-4 inline-block text-sm">
        Back to my jobs
      </TextLink>
      <AsyncContent request={request} label="Loading job">
        {(job) => (
          <>
            <PageHeader
              title={job.title}
              description={<JobStatusBadge job={job} />}
              action={
                <div className="flex flex-wrap gap-3">
                  {job.status !== 'DRAFT' && (
                    <Link to={`/company/jobs/${job.id}/applicants`} className={buttonClass()}>
                      View applicants
                    </Link>
                  )}
                  <Link to={`/company/jobs/${job.id}/rounds`} className={buttonClass('secondary')}>
                    Recruitment rounds
                  </Link>
                  {job.status === 'DRAFT' && (
                    <>
                      <Link to={`/company/jobs/${job.id}/edit`} className={buttonClass('secondary')}>
                        <Pencil className="size-4" aria-hidden="true" />
                        Edit
                      </Link>
                      <Button onClick={() => setPending('publish')}>Publish</Button>
                    </>
                  )}
                  {job.status !== 'DRAFT' && (
                    <FormAction
                      label="Change vacancies"
                      variant="secondary"
                      title="Change the number of vacancies?"
                      description={`Offers that are waiting or accepted use ${job.placesUsed} now.`}
                      confirmLabel="Save vacancies"
                      success="Vacancies saved"
                      initialValues={{ vacancies: String(job.vacancies ?? '') }}
                      validate={validateVacancies}
                      run={({ vacancies }) => changeVacancies(job.id, vacancies)}
                      onDone={request.setData}
                      onFailed={request.reload}
                    >
                      {(field) => <TextField label="Vacancies" inputMode="numeric" {...field('vacancies')} />}
                    </FormAction>
                  )}
                  {job.status === 'PUBLISHED' && (
                    <Button variant="secondary" onClick={() => setPending('close')}>
                      Close job
                    </Button>
                  )}
                </div>
              }
            />
            <div className="max-w-4xl space-y-5">
              <FormAlert message={error} />
              <JobDetails job={job} drivesPath="/company/drives" />
            </div>
          </>
        )}
      </AsyncContent>
      {action && (
        <ConfirmDialog
          title={action.title}
          description={action.description}
          confirmLabel={action.confirmLabel}
          loading={running}
          onConfirm={confirm}
          onCancel={() => setPending(null)}
        />
      )}
    </>
  )
}
