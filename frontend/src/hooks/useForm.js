import { useState } from 'react'
import { getErrorMessage, getFieldErrors } from '../utils/errors'

/**
 * Form state with client-side validation and backend field errors.
 * `clearOnConflict` names a field whose choice is dropped on a 409, because someone else has taken it.
 */
export function useForm({ initialValues, validate, onSubmit, clearOnConflict }) {
  const [values, setValues] = useState(initialValues)
  const [errors, setErrors] = useState({})
  const [formError, setFormError] = useState('')
  const [submitting, setSubmitting] = useState(false)
  // Lets a form reload its options, because a failed save can mean that they are out of date.
  const [failures, setFailures] = useState(0)

  /** Props for an input: name, value, change handler and its error. */
  const field = (name) => ({
    name,
    value: values[name],
    error: errors[name],
    onChange: (event) => {
      const { value } = event.target
      setValues((current) => ({ ...current, [name]: value }))
      setErrors((current) => ({ ...current, [name]: undefined }))
    },
  })

  const handleSubmit = async (event) => {
    event.preventDefault()
    const form = event.currentTarget
    if (submitting) return

    const clientErrors = validate(values)
    setErrors(clientErrors)
    setFormError('')

    const firstInvalid = Object.keys(clientErrors)[0]
    if (firstInvalid) {
      form.elements[firstInvalid]?.focus()
      return
    }

    setSubmitting(true)
    try {
      await onSubmit(values)
    } catch (error) {
      setErrors(getFieldErrors(error))
      setFormError(getErrorMessage(error))
      if (clearOnConflict && error.response?.status === 409) {
        setValues((current) => ({ ...current, [clearOnConflict]: '' }))
      }
      setFailures((count) => count + 1)
    } finally {
      setSubmitting(false)
    }
  }

  return { field, formError, failures, submitting, handleSubmit }
}
