import { useCallback } from 'react'
import { Link, Navigate, useNavigate, useParams } from 'react-router'
import toast from 'react-hot-toast'
import { getDrive, rescheduleDrive } from '../../api/drives'
import AsyncContent from '../../components/AsyncContent'
import Button from '../../components/Button'
import Card from '../../components/Card'
import FormAlert from '../../components/FormAlert'
import PageHeader from '../../components/PageHeader'
import TextField from '../../components/TextField'
import { buttonClass } from '../../components/buttonStyles'
import { useFetch } from '../../hooks/useFetch'
import { useForm } from '../../hooks/useForm'
import { needsSlot } from '../../utils/drives'
import { formatDrivePeriod } from '../../utils/format'
import { validateReschedule } from '../../utils/validation'
import SlotSelect from './SlotSelect'

function RescheduleForm({ drive, onSave, cancelTo }) {
  const { field, formError, failures, submitting, handleSubmit } = useForm({
    initialValues: { slotId: '', registrationDeadline: drive.registrationDeadline ?? '' },
    validate: validateReschedule,
    onSubmit: onSave,
    clearOnConflict: 'slotId',
  })

  return (
    <form onSubmit={handleSubmit} noValidate className="space-y-5">
      <FormAlert message={formError} />
      <TextField label="Current date and time" value={formatDrivePeriod(drive)} readOnly />
      <SlotSelect key={failures} {...field('slotId')} />
      <TextField
        label="Registration deadline"
        type="date"
        hint="Must be on or before the new date"
        {...field('registrationDeadline')}
      />
      <p className="text-sm text-slate-600">
        Jobs, applications and interviews stay as they are. Interviews keep their own times, so the company may need to
        reschedule them.
      </p>
      <div className="flex justify-end gap-3 border-t border-slate-200 pt-5">
        <Link to={cancelTo} className={buttonClass('secondary')}>
          Cancel
        </Link>
        <Button type="submit" loading={submitting}>
          {needsSlot(drive) ? 'Assign slot' : 'Reschedule drive'}
        </Button>
      </div>
    </form>
  )
}

/** Moves a drive to another slot, or gives an older drive its first slot. */
export default function RescheduleDrivePage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const request = useFetch(useCallback(() => getDrive(id), [id]))
  const detailsPath = `/tpo/drives/${id}`

  const save = async (form) => {
    await rescheduleDrive(id, form)
    toast.success('Drive scheduled')
    navigate(detailsPath, { replace: true })
  }

  return (
    <AsyncContent request={request} label="Loading placement drive">
      {({ drive }) =>
        drive.status === 'SCHEDULED' ? (
          <>
            <PageHeader
              title={needsSlot(drive) ? 'Assign a slot' : 'Reschedule placement drive'}
              description={needsSlot(drive) ? drive.companyName : `${drive.companyName}. The old slot becomes available again.`}
            />
            <Card className="max-w-3xl">
              <RescheduleForm drive={drive} onSave={save} cancelTo={detailsPath} />
            </Card>
          </>
        ) : (
          <Navigate to={detailsPath} replace />
        )
      }
    </AsyncContent>
  )
}
