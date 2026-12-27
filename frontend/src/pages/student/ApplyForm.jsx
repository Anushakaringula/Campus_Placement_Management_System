import { useState } from 'react'
import toast from 'react-hot-toast'
import { applyForJob } from '../../api/applications'
import { getMyResumes } from '../../api/resumes'
import AsyncContent from '../../components/AsyncContent'
import Button from '../../components/Button'
import ConfirmDialog from '../../components/ConfirmDialog'
import SelectField from '../../components/SelectField'
import TextField from '../../components/TextField'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'
import { useForm } from '../../hooks/useForm'
import { validateApplication } from '../../utils/validation'
import { getErrorMessage } from '../../utils/errors'

/** The choice as the backend expects it: a saved resume, a link, or neither. */
function toResume({ resume, resumeUrl }) {
  if (resume === 'LINK') return { resumeUrl: resumeUrl.trim() }
  return resume ? { resumeId: Number(resume) } : {}
}

/** onFailed reloads the job, because its status or the student's eligibility may have changed. */
function ResumeChoice({ job, resumes, onApplied, onFailed }) {
  const [confirming, setConfirming] = useState(false)
  const [sending, setSending] = useState(false)
  const [resume, setResume] = useState({})

  // Submitting the form only opens the confirmation. The request is sent after that.
  const { field, handleSubmit } = useForm({
    initialValues: { resume: String(resumes.find((r) => r.isDefault)?.id ?? ''), resumeUrl: '' },
    validate: validateApplication,
    onSubmit: async (values) => {
      setResume(toResume(values))
      setConfirming(true)
    },
  })

  const send = async () => {
    setSending(true)
    try {
      const application = await applyForJob(job.id, resume)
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
        <SelectField
          label="Resume"
          optional
          placeholder="No resume"
          options={[
            ...resumes.map((r) => [
              String(r.id),
              `Version ${r.version}: ${r.fileName}${r.isDefault ? ' (default)' : ''}`,
            ]),
            ['LINK', 'Use a link instead'],
          ]}
          hint="The company keeps access to exactly this version."
          {...field('resume')}
        />
        {field('resume').value === 'LINK' && (
          <TextField
            label="Resume link"
            type="url"
            placeholder="https://"
            hint="Make sure the company can open it."
            {...field('resumeUrl')}
          />
        )}
        <TextLink to="/student/resumes" className="inline-block text-sm">
          {resumes.length > 0 ? 'Manage my resumes' : 'Upload a resume first'}
        </TextLink>
        <Button type="submit" className="w-full">
          Apply
        </Button>
      </form>
      {confirming && (
        <ConfirmDialog
          title="Apply for this job?"
          description={`${job.companyName} will see your name, email, academic profile and resume. You can apply for each job only once.`}
          confirmLabel="Submit application"
          loading={sending}
          onConfirm={send}
          onCancel={() => setConfirming(false)}
        />
      )}
    </>
  )
}

/** The form starts only when the resumes are known, so the default can be chosen from the start. */
export default function ApplyForm(props) {
  const request = useFetch(getMyResumes)
  return (
    <AsyncContent request={request} label="Loading your resumes">
      {(resumes) => <ResumeChoice {...props} resumes={resumes} />}
    </AsyncContent>
  )
}
