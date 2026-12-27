import toast from 'react-hot-toast'
import { useState } from 'react'
import { FileText } from 'lucide-react'
import { deleteResume, getMyResumes, myResumePath, setDefaultResume } from '../../api/resumes'
import AsyncContent from '../../components/AsyncContent'
import Badge from '../../components/Badge'
import Button from '../../components/Button'
import Card from '../../components/Card'
import ConfirmAction from '../../components/ConfirmAction'
import EmptyState from '../../components/EmptyState'
import PageHeader from '../../components/PageHeader'
import ResumeActions from '../../components/ResumeActions'
import { useFetch } from '../../hooks/useFetch'
import { getErrorMessage } from '../../utils/errors'
import { formatDateTime } from '../../utils/format'
import { formatFileSize } from '../../utils/resumes'
import UploadResumeForm from './UploadResumeForm'

const usedBy = (count) => (count === 1 ? 'Submitted with 1 application' : `Submitted with ${count} applications`)

function ResumeRow({ resume, isOnly, onChanged }) {
  const [saving, setSaving] = useState(false)
  const name = `version ${resume.version}`

  const makeDefault = async () => {
    setSaving(true)
    try {
      await setDefaultResume(resume.id)
      toast.success(`Version ${resume.version} is now your default`)
    } catch (error) {
      if (error.response?.status !== 401) toast.error(getErrorMessage(error))
    } finally {
      setSaving(false)
      onChanged()
    }
  }

  return (
    <li className="flex flex-wrap items-start justify-between gap-x-6 gap-y-3 px-5 py-4">
      <div className="min-w-0 flex-1 basis-60 text-sm">
        <p className="flex flex-wrap items-center gap-2 font-medium text-slate-900">
          Version {resume.version}
          {resume.isDefault && <Badge tone="info">Default</Badge>}
        </p>
        <p className="mt-0.5 break-words text-slate-700">{resume.fileName}</p>
        <p className="mt-0.5 text-xs text-slate-500">
          {formatDateTime(resume.uploadedAt)}, {formatFileSize(resume.sizeBytes)}
        </p>
        {resume.applications > 0 && (
          <p className="mt-0.5 text-xs text-slate-500">{usedBy(resume.applications)}, so it cannot be deleted</p>
        )}
        <div className="mt-2">
          <ResumeActions path={myResumePath(resume.id)} fileName={resume.fileName} label={name} />
        </div>
      </div>
      <div className="flex flex-wrap gap-2">
        {!resume.isDefault && (
          <Button variant="secondary" loading={saving} onClick={makeDefault} aria-label={`Make ${name} the default`}>
            Make default
          </Button>
        )}
        {resume.applications === 0 && (!resume.isDefault || isOnly) && (
          <ConfirmAction
            label="Delete"
            ariaLabel={`Delete ${name}`}
            variant="secondary"
            title={`Delete ${name}?`}
            description={`${resume.fileName} will be deleted for good.`}
            confirmLabel="Delete resume"
            success="Resume deleted"
            run={() => deleteResume(resume.id)}
            onDone={onChanged}
            onFailed={onChanged}
          />
        )}
      </div>
    </li>
  )
}

export default function ResumesPage() {
  const request = useFetch(getMyResumes)

  /** Loads the list again without replacing it by a spinner. */
  const refresh = () => getMyResumes().then(request.setData, request.reload)

  return (
    <>
      <PageHeader
        title="My resumes"
        description="Every upload is a new version. An application always keeps the version you submitted."
      />
      <AsyncContent request={request} label="Loading resumes">
        {(resumes) => (
          <div className="grid items-start gap-5 lg:grid-cols-3">
            <Card title="Upload a resume" className="lg:order-last">
              <UploadResumeForm isFirst={resumes.length === 0} onUploaded={refresh} />
            </Card>
            <section
              aria-label="Version history"
              className="rounded-lg border border-slate-200 bg-white shadow-xs lg:col-span-2"
            >
              {resumes.length > 0 ? (
                <ul className="divide-y divide-slate-200">
                  {resumes.map((resume) => (
                    <ResumeRow key={resume.id} resume={resume} isOnly={resumes.length === 1} onChanged={refresh} />
                  ))}
                </ul>
              ) : (
                <EmptyState
                  icon={FileText}
                  title="No resumes yet"
                  description="Upload a PDF to use it in your applications. The first one becomes your default."
                />
              )}
            </section>
          </div>
        )}
      </AsyncContent>
    </>
  )
}
