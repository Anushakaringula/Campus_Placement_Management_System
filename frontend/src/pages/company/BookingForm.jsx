import { Link } from 'react-router'
import Button from '../../components/Button'
import FormAlert from '../../components/FormAlert'
import SelectField from '../../components/SelectField'
import TextField from '../../components/TextField'
import { buttonClass } from '../../components/buttonStyles'
import { useForm } from '../../hooks/useForm'
import { DRIVE_MODES } from '../../utils/drives'
import { todayInIndia } from '../../utils/slots'
import { validateBooking } from '../../utils/validation'

export default function BookingForm({ slot, onSave, cancelTo }) {
  const { field, formError, submitting, handleSubmit } = useForm({
    initialValues: {
      driveTitle: '',
      mode: '',
      expectedParticipants: '',
      registrationDeadline: '',
      recruitmentRounds: '',
      infrastructureRequirements: '',
      additionalNotes: '',
    },
    validate: (values) => validateBooking(values, slot),
    onSubmit: onSave,
  })

  return (
    <form onSubmit={handleSubmit} noValidate className="space-y-5">
      <FormAlert message={formError} />
      <TextField label="Drive title" hint="Students see this, such as Campus hiring 2027" {...field('driveTitle')} />
      <div className="grid gap-5 sm:grid-cols-2">
        <SelectField
          label="Mode"
          placeholder="Choose a mode"
          options={Object.entries(DRIVE_MODES)}
          hint="The placement office arranges the venue"
          {...field('mode')}
        />
        <TextField label="Expected participants" inputMode="numeric" {...field('expectedParticipants')} />
        <TextField
          label="Registration deadline"
          type="date"
          min={todayInIndia()}
          max={slot.startAt.slice(0, 10)}
          hint="On or before the drive date"
          {...field('registrationDeadline')}
        />
      </div>
      <TextField
        label="Recruitment rounds"
        multiline
        rows={4}
        hint="Such as online test, technical interview and HR interview"
        {...field('recruitmentRounds')}
      />
      <TextField
        label="Infrastructure requirements"
        optional
        multiline
        rows={3}
        hint="Such as computer labs, projectors or interview rooms"
        {...field('infrastructureRequirements')}
      />
      <TextField label="Additional notes" optional multiline rows={3} {...field('additionalNotes')} />
      <div className="flex justify-end gap-3 border-t border-slate-200 pt-5">
        <Link to={cancelTo} className={buttonClass('secondary')}>
          Cancel
        </Link>
        <Button type="submit" loading={submitting}>
          Send request
        </Button>
      </div>
    </form>
  )
}
