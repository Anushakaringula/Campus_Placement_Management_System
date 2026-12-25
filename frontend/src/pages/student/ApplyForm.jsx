import { useState } from 'react'
import toast from 'react-hot-toast'
import { applyForJob } from '../../api/applications'
import Button from '../../components/Button'
import ConfirmDialog from '../../components/ConfirmDialog'
import TextField from '../../components/TextField'
import { useForm } from '../../hooks/useForm'
import { validateApplication } from '../../utils/validation'
import { getErrorMessage } from '../../utils/errors'

/** onFailed reloads the job, because its status or the student's eligibility may have changed. */
export default function ApplyForm({ job, onApplied, onFailed }) {
  const [confirming, setConfirming] = useState(false)
  const [sending, setSending] = useState(false)
  const [resumeUrl, setResumeUrl] = useState('')

  // Submitting the form only opens the confirmation. The request is sent after that.
  const { field, handleSubmit } = useForm({
    initialValues: { resumeUrl: '' },
    validate: validateApplication,
    onSubmit: async (values) => {
      setResumeUrl(values.resumeUrl)
      setConfirming(true)
    },
  })

  const send = async () => {
    setSending(true)
    try {
      const application = await applyForJob(job.id, resumeUrl)
      toast.success('Application submitted')
      setConfirming(false)
      onApplied(application)
    } catch (error) {
      if (error.response?.status !== 401) toast.error(getErrorMessage(error), { duration: 7000 })
      setConfirming(false)
      onFailed()
    } finally {
      setSending(false)
    }
  }

  return (
    <>
      <form onSubmit={handleSubmit} noValidate className="mt-5 space-y-4">
        <TextField
          label="Resume link"
          type="url"
          optional
          placeholder="https://"
          hint="Make sure the company can open it."
          {...field('resumeUrl')}
        />
        <Button type="submit" className="w-full">
          Apply
        </Button>
      </form>
      {confirming && (
        <ConfirmDialog
          title="Apply for this job?"
          description={`${job.companyName} will see your name, email and academic profile. You can apply for each job only once.`}
          confirmLabel="Submit application"
          loading={sending}
          onConfirm={send}
          onCancel={() => setConfirming(false)}
        />
      )}
    </>
  )
}
