import { Link } from 'react-router'
import Button from '../../components/Button'
import FormAlert from '../../components/FormAlert'
import SelectField from '../../components/SelectField'
import TextField from '../../components/TextField'
import { buttonClass } from '../../components/buttonStyles'
import { useForm } from '../../hooks/useForm'
import { DRIVE_MODES } from '../../utils/drives'
import { formatDrivePeriod } from '../../utils/format'
import { validateDrive } from '../../utils/validation'
import SlotSelect from './SlotSelect'

/** Pass `companies` to create a drive, or `drive` to edit one. The company never changes, and rescheduling changes the slot. */
export default function DriveForm({ drive, companies, onSave, cancelTo }) {
  const { field, formError, failures, submitting, handleSubmit } = useForm({
    initialValues: {
      companyId: '',
      slotId: '',
      title: drive?.title ?? '',
      registrationDeadline: drive?.registrationDeadline ?? '',
      mode: drive?.mode ?? '',
      venue: drive?.venue ?? '',
    },
    validate: (values) => validateDrive(values, drive),
    onSubmit: onSave,
    clearOnConflict: 'slotId',
  })
  const mode = field('mode')

  return (
    <form onSubmit={handleSubmit} noValidate className="space-y-5">
      <FormAlert message={formError} />
      {drive ? (
        <>
          <TextField label="Company" value={drive.companyName} readOnly hint="Cannot be changed after creation" />
          <TextField
            label="Date and time"
            value={formatDrivePeriod(drive)}
            readOnly
            hint="To change it, reschedule the drive"
          />
        </>
      ) : (
        <>
          <SelectField
            label="Company"
            placeholder="Choose a company"
            options={companies.map((company) => [company.id, company.companyName])}
            hint="Cannot be changed later"
            {...field('companyId')}
          />
          <SlotSelect key={failures} {...field('slotId')} />
        </>
      )}
      <TextField label="Title" optional hint="Such as Campus hiring 2027" {...field('title')} />
      <div className="grid gap-5 sm:grid-cols-2">
        <TextField
          label="Registration deadline"
          type="date"
          hint="Students can apply until the end of this day"
          {...field('registrationDeadline')}
        />
        <SelectField label="Mode" placeholder="Choose a mode" options={Object.entries(DRIVE_MODES)} {...mode} />
        {mode.value !== 'ONLINE' && (
          <TextField label="Venue" hint="Needed for offline and hybrid drives" {...field('venue')} />
        )}
      </div>
      <div className="flex justify-end gap-3 border-t border-slate-200 pt-5">
        <Link to={cancelTo} className={buttonClass('secondary')}>
          Cancel
        </Link>
        <Button type="submit" loading={submitting}>
          {drive ? 'Save changes' : 'Create drive'}
        </Button>
      </div>
    </form>
  )
}
