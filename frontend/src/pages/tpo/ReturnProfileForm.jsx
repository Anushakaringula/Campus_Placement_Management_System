import toast from 'react-hot-toast'
import { rejectStudent } from '../../api/students'
import Button from '../../components/Button'
import FormAlert from '../../components/FormAlert'
import TextField from '../../components/TextField'
import { useForm } from '../../hooks/useForm'
import { validateRejection } from '../../utils/validation'

export default function ReturnProfileForm({ student, onDone, onCancel }) {
  const { field, formError, submitting, handleSubmit } = useForm({
    initialValues: { reason: '' },
    validate: validateRejection,
    onSubmit: async ({ reason }) => {
      const updated = await rejectStudent(student.id, reason)
      toast.success('Profile returned to the student')
      onDone(updated)
    },
  })

  return (
    <form onSubmit={handleSubmit} noValidate className="space-y-4">
      <FormAlert message={formError} />
      <TextField
        label="What needs correcting?"
        multiline
        rows={4}
        hint="The student sees this message."
        {...field('reason')}
      />
      <div className="flex flex-wrap gap-3">
        <Button type="submit" loading={submitting}>
          Return profile
        </Button>
        <Button variant="secondary" onClick={onCancel} disabled={submitting}>
          Cancel
        </Button>
      </div>
    </form>
  )
}
