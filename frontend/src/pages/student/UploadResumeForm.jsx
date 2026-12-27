import { useId, useRef, useState } from 'react'
import toast from 'react-hot-toast'
import { uploadResume } from '../../api/resumes'
import Button from '../../components/Button'
import FormAlert from '../../components/FormAlert'
import { getErrorMessage, getFieldErrors } from '../../utils/errors'
import { formatFileSize, validateResumeFile } from '../../utils/resumes'

/** A new file never replaces an old one. It becomes the next version. */
export default function UploadResumeForm({ isFirst, onUploaded }) {
  const id = useId()
  const inputRef = useRef(null)
  const [file, setFile] = useState(null)
  const [makeDefault, setMakeDefault] = useState(false)
  const [fileError, setFileError] = useState('')
  const [formError, setFormError] = useState('')
  // Null while nothing is being uploaded.
  const [progress, setProgress] = useState(null)
  const uploading = progress !== null

  const choose = (event) => {
    const chosen = event.target.files[0] ?? null
    setFile(chosen)
    setFileError(chosen ? validateResumeFile(chosen) : '')
    setFormError('')
  }

  const submit = async (event) => {
    event.preventDefault()
    if (uploading) return
    const problem = validateResumeFile(file)
    setFileError(problem)
    setFormError('')
    if (problem) {
      inputRef.current.focus()
      return
    }

    setProgress(0)
    try {
      const resume = await uploadResume({ file, makeDefault }, setProgress)
      toast.success(`Version ${resume.version} uploaded`)
      inputRef.current.value = ''
      setFile(null)
      setMakeDefault(false)
      onUploaded()
    } catch (error) {
      const { file: problemWithFile } = getFieldErrors(error)
      if (problemWithFile) setFileError(problemWithFile)
      else if (error.response?.status !== 401) setFormError(getErrorMessage(error))
    } finally {
      setProgress(null)
    }
  }

  return (
    <form onSubmit={submit} noValidate className="space-y-4">
      <FormAlert message={formError} />
      <div>
        <label htmlFor={id} className="block text-sm font-medium text-slate-700">
          PDF file
        </label>
        <input
          ref={inputRef}
          id={id}
          name="file"
          type="file"
          accept="application/pdf,.pdf"
          onChange={choose}
          disabled={uploading}
          aria-invalid={Boolean(fileError)}
          aria-describedby={`${id}-message`}
          className="mt-1.5 block w-full rounded-md border border-slate-300 text-sm text-slate-700 file:mr-3 file:border-0 file:bg-slate-100 file:px-3 file:py-2 file:text-sm file:font-medium file:text-slate-700"
        />
        <p id={`${id}-message`} className={`mt-1.5 text-xs ${fileError ? 'text-red-700' : 'text-slate-500'}`}>
          {fileError || (file ? formatFileSize(file.size) : 'Up to 5 MB, without a password.')}
        </p>
      </div>
      {!isFirst && (
        <label className="flex items-center gap-2 text-sm text-slate-700">
          <input
            type="checkbox"
            name="makeDefault"
            checked={makeDefault}
            onChange={(event) => setMakeDefault(event.target.checked)}
            disabled={uploading}
            className="size-4 accent-navy-800"
          />
          Make this my default resume
        </label>
      )}
      {uploading && (
        <div>
          <div
            role="progressbar"
            aria-label="Upload progress"
            aria-valuemin={0}
            aria-valuemax={100}
            aria-valuenow={progress}
            className="h-2 overflow-hidden rounded-full bg-slate-200"
          >
            <div className="h-full bg-navy-700 transition-[width]" style={{ width: `${progress}%` }} />
          </div>
          <p className="mt-1.5 text-xs text-slate-500 tabular-nums">
            {progress < 100 ? `${progress}% uploaded` : 'Checking the file'}
          </p>
        </div>
      )}
      <Button type="submit" loading={uploading} className="w-full">
        Upload resume
      </Button>
    </form>
  )
}
