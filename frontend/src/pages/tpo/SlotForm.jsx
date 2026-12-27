import { Link } from 'react-router'
import Button from '../../components/Button'
import FormAlert from '../../components/FormAlert'
import TextField from '../../components/TextField'
import { buttonClass } from '../../components/buttonStyles'
import { useForm } from '../../hooks/useForm'
import { todayInIndia } from '../../utils/dates'
import { SLOT_PRESETS } from '../../utils/slots'
import { validateSlot } from '../../utils/validation'

/** Creates a slot, or edits the one passed in. */
export default function SlotForm({ slot, onSave, cancelTo }) {
  const { field, formError, submitting, handleSubmit } = useForm({
    initialValues: {
      date: slot?.startAt.slice(0, 10) ?? '',
      startAt: slot?.startAt.slice(11, 16) ?? '',
      endAt: slot?.endAt.slice(11, 16) ?? '',
      notes: slot?.notes ?? '',
    },
    validate: validateSlot,
    onSubmit: onSave,
  })
  const start = field('startAt')
  const end = field('endAt')

  const applyPreset = (startAt, endAt) => {
    start.onChange({ target: { value: startAt } })
    end.onChange({ target: { value: endAt } })
  }

  return (
    <form onSubmit={handleSubmit} noValidate className="space-y-5">
      <FormAlert message={formError} />
      <TextField label="Date" type="date" min={todayInIndia()} {...field('date')} />
      <div role="group" aria-label="Common times" className="flex flex-wrap gap-2">
        {SLOT_PRESETS.map(([label, startAt, endAt]) => (
          <Button key={label} variant="secondary" onClick={() => applyPreset(startAt, endAt)}>
            {label}
          </Button>
        ))}
      </div>
      <div className="grid gap-5 sm:grid-cols-2">
        <TextField label="Start time" type="time" hint="Indian time (IST)" {...start} />
        <TextField label="End time" type="time" hint="On the same day" {...end} />
      </div>
      <TextField
        label="Notes"
        optional
        multiline
        rows={3}
        hint="Only the placement office sees these"
        {...field('notes')}
      />
      <div className="flex justify-end gap-3 border-t border-slate-200 pt-5">
        <Link to={cancelTo} className={buttonClass('secondary')}>
          Cancel
        </Link>
        <Button type="submit" loading={submitting}>
          {slot ? 'Save changes' : 'Create slot'}
        </Button>
      </div>
    </form>
  )
}
