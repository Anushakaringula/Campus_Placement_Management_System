import { useState } from 'react'
import toast from 'react-hot-toast'
import { Download, Eye } from 'lucide-react'
import { getResumeFile } from '../api/resumes'
import { getErrorMessage } from '../utils/errors'
import { saveFile } from '../utils/files'
import ResumePreview from './ResumePreview'

const LINK =
  'inline-flex items-center gap-1 font-medium text-navy-700 underline-offset-4 hover:underline disabled:opacity-60'

/** `path` comes from api/resumes. `label` tells the buttons of several rows apart for screen readers. */
export default function ResumeActions({ path, fileName, label = fileName }) {
  const [previewing, setPreviewing] = useState(false)
  const [downloading, setDownloading] = useState(false)

  const download = async () => {
    setDownloading(true)
    try {
      saveFile(await getResumeFile(path), fileName)
    } catch (error) {
      if (error.response?.status !== 401) toast.error(getErrorMessage(error))
    } finally {
      setDownloading(false)
    }
  }

  return (
    <span className="inline-flex gap-4">
      <button type="button" onClick={() => setPreviewing(true)} aria-label={`Preview ${label}`} className={LINK}>
        <Eye className="size-3.5" aria-hidden="true" />
        Preview
      </button>
      <button
        type="button"
        onClick={download}
        disabled={downloading}
        aria-label={`Download ${label}`}
        className={LINK}
      >
        <Download className="size-3.5" aria-hidden="true" />
        Download
      </button>
      {previewing && <ResumePreview path={path} fileName={fileName} onClose={() => setPreviewing(false)} />}
    </span>
  )
}
