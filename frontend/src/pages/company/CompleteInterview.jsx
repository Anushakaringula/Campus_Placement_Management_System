import { useState } from 'react'
import toast from 'react-hot-toast'
import { completeInterview } from '../../api/interviews'
import Button from '../../components/Button'
import ConfirmDialog from '../../components/ConfirmDialog'
import TextField from '../../components/TextField'
import { getErrorMessage, getFieldErrors } from '../../utils/errors'

const MAX_FEEDBACK = 5000

/** A confirmation dialog with an optional feedback box. */
export default function CompleteInterview({ interview, onDone, onFailed }) {
  const [open, setOpen] = useState(false)
  const [feedback, setFeedback] = useState('')
  const [error, setError] = useState('')
  const [saving, setSaving] = useState(false)

  const save = async () => {
    if (feedback.trim().length > MAX_FEEDBACK) {
      setError('Feedback must be 5,000 characters or fewer')
      return
    }
    setSaving(true)
    try {
      const updated = await completeInterview(interview.id, feedback)
      toast.success('Interview completed')
      setOpen(false)
      onDone(updated)
    } catch (failure) {
      const fieldError = getFieldErrors(failure).feedback
      if (fieldError) {
        setError(fieldError)
        return
      }
      if (failure.response?.status !== 401) toast.error(getErrorMessage(failure))
      setOpen(false)
      onFailed()
    } finally {
      setSaving(false)
    }
  }

  return (
    <>
      <Button aria-label={`Complete ${interview.roundName} for ${interview.studentName}`} onClick={() => setOpen(true)}>
        Complete
      </Button>
      {open && (
        <ConfirmDialog
          title={`Complete ${interview.roundName}?`}
          description="The interview cannot be changed afterwards. Select or reject the applicant separately."
          confirmLabel="Mark as completed"
          loading={saving}
          onConfirm={save}
          onCancel={() => setOpen(false)}
        >
          <TextField
            label="Internal feedback"
            optional
            multiline
            rows={4}
            name="feedback"
            value={feedback}
            error={error}
            hint="Only your company can see this. The student cannot."
            onChange={(event) => {
              setFeedback(event.target.value)
              setError('')
            }}
          />
        </ConfirmDialog>
      )}
    </>
  )
}
