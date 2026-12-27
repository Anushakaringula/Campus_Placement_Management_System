import { useEffect, useId, useRef } from 'react'
import Button from './Button'

/** Mount this to open it. Optional children, such as a field, go above the buttons. The native dialog handles focus trapping and Escape. */
export default function ConfirmDialog({
  title,
  description,
  confirmLabel,
  cancelLabel = 'Cancel',
  loading,
  onConfirm,
  onCancel,
  children,
}) {
  const ref = useRef(null)
  const id = useId()

  useEffect(() => {
    const dialog = ref.current
    dialog.showModal()
    return () => dialog.close()
  }, [])

  return (
    <dialog
      ref={ref}
      aria-labelledby={`${id}-title`}
      aria-describedby={`${id}-description`}
      onCancel={(event) => {
        event.preventDefault()
        if (!loading) onCancel()
      }}
      className="m-auto w-full max-w-md rounded-lg text-left whitespace-normal border border-slate-200 bg-white p-6 shadow-lg backdrop:bg-slate-900/50"
    >
      <h2 id={`${id}-title`} className="text-base font-semibold text-slate-900">
        {title}
      </h2>
      <p id={`${id}-description`} className="mt-2 text-sm text-slate-600">
        {description}
      </p>
      {children && <div className="mt-4">{children}</div>}
      <div className="mt-6 flex justify-end gap-3">
        <Button variant="secondary" onClick={onCancel} disabled={loading}>
          {cancelLabel}
        </Button>
        <Button onClick={onConfirm} loading={loading}>
          {confirmLabel}
        </Button>
      </div>
    </dialog>
  )
}
