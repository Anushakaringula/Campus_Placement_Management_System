import { useCallback, useEffect, useRef, useState } from 'react'
import { Download, X } from 'lucide-react'
import { getResumeFile } from '../api/resumes'
import { useFetch } from '../hooks/useFetch'
import { saveFile } from '../utils/files'
import AsyncContent from './AsyncContent'
import Button from './Button'

/** The browser's own PDF viewer. The address exists only in this tab and only while this is open. */
function PdfFrame({ file, title }) {
  const [url, setUrl] = useState(null)

  useEffect(() => {
    const created = URL.createObjectURL(file)
    // eslint-disable-next-line react-hooks/set-state-in-effect
    setUrl(created)
    return () => URL.revokeObjectURL(created)
  }, [file])

  return url && <iframe src={url} title={title} className="size-full" />
}

/** Mount this to open it. */
export default function ResumePreview({ path, fileName, onClose }) {
  const ref = useRef(null)
  const request = useFetch(useCallback(() => getResumeFile(path), [path]))

  useEffect(() => {
    const dialog = ref.current
    dialog.showModal()
    return () => dialog.close()
  }, [])

  return (
    <dialog
      ref={ref}
      aria-label={`Preview of ${fileName}`}
      onCancel={(event) => {
        event.preventDefault()
        onClose()
      }}
      className="m-auto h-[92dvh] max-h-none w-[min(60rem,95vw)] max-w-none rounded-lg border border-slate-200 bg-white whitespace-normal shadow-lg backdrop:bg-slate-900/50"
    >
      <div className="flex h-full flex-col">
        <div className="flex items-center gap-3 border-b border-slate-200 px-4 py-3">
          <h2 className="min-w-0 flex-1 truncate text-sm font-semibold text-slate-900">{fileName}</h2>
          <Button variant="secondary" disabled={!request.data} onClick={() => saveFile(request.data, fileName)}>
            <Download className="size-4" aria-hidden="true" />
            Download
          </Button>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close preview"
            className="rounded-md p-2 text-slate-600 hover:bg-slate-100"
          >
            <X className="size-5" aria-hidden="true" />
          </button>
        </div>
        <div className="min-h-0 flex-1">
          <AsyncContent request={request} label="Loading resume">
            {(file) => <PdfFrame file={file} title={fileName} />}
          </AsyncContent>
        </div>
        <p className="border-t border-slate-200 px-4 py-2 text-xs text-slate-500">
          Nothing to see? Some phones cannot show a PDF here. Use Download instead.
        </p>
      </div>
    </dialog>
  )
}
