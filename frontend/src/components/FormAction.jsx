import { useRef, useState } from 'react'
import toast from 'react-hot-toast'
import { useForm } from '../hooks/useForm'
import { getErrorMessage } from '../utils/errors'
import Button from './Button'
import ConfirmDialog from './ConfirmDialog'
import FormAlert from './FormAlert'

const isStale = (error) => [404, 409].includes(error.response?.status)

function FormDialog({ initialValues, validate, run, success, onDone, onFailed, onClose, children, ...dialog }) {
  const form = useRef(null)
  const { field, formError, submitting, handleSubmit } = useForm({
    initialValues,
    validate,
    onSubmit: async (values) => {
      let result
      try {
        result = await run(values)
      } catch (error) {
        // Invalid input and network problems stay in the dialog, so nothing typed is lost.
        if (!isStale(error)) throw error
        toast.error(getErrorMessage(error))
        onClose()
        onFailed()
        return
      }
      toast.success(success)
      onClose()
      onDone(result)
    },
  })

  return (
    <ConfirmDialog {...dialog} loading={submitting} onConfirm={() => form.current.requestSubmit()} onCancel={onClose}>
      <form ref={form} onSubmit={handleSubmit} noValidate className="space-y-4">
        <FormAlert message={formError} />
        {children(field)}
      </form>
    </ConfirmDialog>
  )
}

/**
 * Like ConfirmAction, with a small form in the dialog. children(field) renders its fields.
 * onDone(result) runs on success. onFailed() runs if someone else changed the record first.
 */
export default function FormAction({ label, ariaLabel, variant, ...dialog }) {
  const [open, setOpen] = useState(false)

  return (
    <>
      <Button variant={variant} aria-label={ariaLabel} onClick={() => setOpen(true)}>
        {label}
      </Button>
      {open && <FormDialog {...dialog} onClose={() => setOpen(false)} />}
    </>
  )
}
