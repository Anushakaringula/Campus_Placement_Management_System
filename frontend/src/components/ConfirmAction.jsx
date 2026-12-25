import { useState } from 'react'
import toast from 'react-hot-toast'
import { getErrorMessage } from '../utils/errors'
import Button from './Button'
import ConfirmDialog from './ConfirmDialog'

/**
 * A button that asks for confirmation, then runs an API call.
 * onDone(result) runs on success. onFailed() runs on failure, so the page can
 * reload: the usual cause is that someone else changed the record first.
 */
export default function ConfirmAction({
  label,
  ariaLabel,
  variant,
  className,
  title,
  description,
  confirmLabel,
  success,
  run,
  onDone,
  onFailed,
}) {
  const [open, setOpen] = useState(false)
  const [running, setRunning] = useState(false)

  const confirm = async () => {
    setRunning(true)
    try {
      const result = await run()
      toast.success(success)
      setOpen(false)
      onDone(result)
    } catch (error) {
      if (error.response?.status !== 401) toast.error(getErrorMessage(error))
      setOpen(false)
      onFailed?.()
    } finally {
      setRunning(false)
    }
  }

  return (
    <>
      <Button variant={variant} className={className} aria-label={ariaLabel} onClick={() => setOpen(true)}>
        {label}
      </Button>
      {open && (
        <ConfirmDialog
          title={title}
          description={description}
          confirmLabel={confirmLabel}
          loading={running}
          onConfirm={confirm}
          onCancel={() => setOpen(false)}
        />
      )}
    </>
  )
}
