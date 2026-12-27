import { Link } from 'react-router'
import Button from '../../components/Button'
import FormAlert from '../../components/FormAlert'
import SelectField from '../../components/SelectField'
import TextField from '../../components/TextField'
import { buttonClass } from '../../components/buttonStyles'
import { useForm } from '../../hooks/useForm'
import { INTERVIEW_MODES } from '../../utils/interviews'
import { ROUND_TYPES } from '../../utils/rounds'
import { validateRound } from '../../utils/validation'

const REQUIRED = [
  ['true', 'Mandatory: candidates must pass it'],
  ['false', 'Optional: it never ends an application'],
]

/** Adds a round, or edits the one passed in. scheduleOnly: recruitment has started, so the rest is fixed. */
export default function RoundForm({ round, scheduleOnly = false, onSave, cancelTo }) {
  const { field, formError, submitting, handleSubmit } = useForm({
    initialValues: {
      type: round?.type ?? '',
      name: round?.name ?? '',
      mandatory: String(round?.mandatory ?? true),
      instructions: round?.instructions ?? '',
      // datetime-local uses YYYY-MM-DDTHH:mm, without seconds.
      scheduledAt: round?.scheduledAt?.slice(0, 16) ?? '',
      mode: round?.mode ?? '',
      venue: round?.venue ?? '',
      meetingLink: round?.meetingLink ?? '',
    },
    validate: validateRound,
    onSubmit: onSave,
  })
  const mode = field('mode')

  return (
    <form onSubmit={handleSubmit} noValidate className="space-y-5">
      <FormAlert message={formError} />
      <div className="grid gap-5 sm:grid-cols-2">
        <SelectField
          label="Type"
          placeholder="Choose a type"
          options={Object.entries(ROUND_TYPES)}
          disabled={scheduleOnly}
          hint="Interview rounds use the interview schedule of each applicant"
          {...field('type')}
        />
        <TextField label="Round name" readOnly={scheduleOnly} hint="Students see this name" {...field('name')} />
      </div>
      <SelectField label="Requirement" options={REQUIRED} disabled={scheduleOnly} {...field('mandatory')} />
      <TextField label="Instructions" optional multiline rows={4} hint="What to bring, how long it takes, the topics" {...field('instructions')} />
      <div className="grid gap-5 sm:grid-cols-2">
        <TextField
          label="Date and time"
          optional
          type="datetime-local"
          hint="Indian time (IST). Most rounds need it before they can be opened"
          {...field('scheduledAt')}
        />
        <SelectField label="Mode" optional placeholder="Decide later" options={Object.entries(INTERVIEW_MODES)} {...mode} />
      </div>
      {mode.value === 'OFFLINE' && <TextField label="Venue" {...field('venue')} />}
      {mode.value === 'ONLINE' && (
        <TextField
          label="Meeting or test link"
          type="url"
          placeholder="https://"
          hint="Only invited students see it"
          {...field('meetingLink')}
        />
      )}
      <div className="flex justify-end gap-3 border-t border-slate-200 pt-5">
        <Link to={cancelTo} className={buttonClass('secondary')}>
          Cancel
        </Link>
        <Button type="submit" loading={submitting}>
          {round ? 'Save changes' : 'Add round'}
        </Button>
      </div>
    </form>
  )
}
