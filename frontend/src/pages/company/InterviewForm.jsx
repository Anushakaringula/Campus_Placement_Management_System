import { Link } from 'react-router'
import Button from '../../components/Button'
import FormAlert from '../../components/FormAlert'
import SelectField from '../../components/SelectField'
import TextField from '../../components/TextField'
import { buttonClass } from '../../components/buttonStyles'
import { useForm } from '../../hooks/useForm'
import { INTERVIEW_MODES } from '../../utils/interviews'
import { validateInterview } from '../../utils/validation'

/** Schedules a new interview, or reschedules the one passed in. `roundName` is a suggestion for a new one. */
export default function InterviewForm({ interview, roundName = '', onSave, cancelTo }) {
  const { field, formError, submitting, handleSubmit } = useForm({
    initialValues: {
      roundName: interview?.roundName ?? roundName,
      // datetime-local uses YYYY-MM-DDTHH:mm, without seconds.
      scheduledAt: interview?.scheduledAt.slice(0, 16) ?? '',
      durationMinutes: String(interview?.durationMinutes ?? 60),
      mode: interview?.mode ?? '',
      venue: interview?.venue ?? '',
      meetingLink: interview?.meetingLink ?? '',
    },
    validate: validateInterview,
    onSubmit: onSave,
  })
  const mode = field('mode')

  return (
    <form onSubmit={handleSubmit} noValidate className="space-y-5">
      <FormAlert message={formError} />
      <TextField label="Round name" hint="Such as Technical Round 1 or HR Round" {...field('roundName')} />
      <div className="grid gap-5 sm:grid-cols-2">
        <TextField label="Date and time" type="datetime-local" hint="Indian time (IST)" {...field('scheduledAt')} />
        <TextField label="Duration (minutes)" inputMode="numeric" {...field('durationMinutes')} />
        <SelectField label="Mode" placeholder="Choose a mode" options={Object.entries(INTERVIEW_MODES)} {...mode} />
      </div>
      {mode.value === 'OFFLINE' && <TextField label="Venue" {...field('venue')} />}
      {mode.value === 'ONLINE' && (
        <TextField
          label="Meeting link"
          type="url"
          placeholder="https://"
          hint="The student uses this link to join"
          {...field('meetingLink')}
        />
      )}
      <div className="flex justify-end gap-3 border-t border-slate-200 pt-5">
        <Link to={cancelTo} className={buttonClass('secondary')}>
          Cancel
        </Link>
        <Button type="submit" loading={submitting}>
          {interview ? 'Save changes' : 'Schedule interview'}
        </Button>
      </div>
    </form>
  )
}
