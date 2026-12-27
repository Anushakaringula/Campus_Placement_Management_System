import { Link } from 'react-router'
import Button from '../../components/Button'
import FormAlert from '../../components/FormAlert'
import SelectField from '../../components/SelectField'
import TextField from '../../components/TextField'
import { buttonClass } from '../../components/buttonStyles'
import { useForm } from '../../hooks/useForm'
import { EMPLOYMENT_TYPES } from '../../utils/offers'
import { validateOffer } from '../../utils/validation'

/** The job only suggests the first values. The offer has its own terms. */
export default function OfferForm({ job, onSave, cancelTo }) {
  const { field, formError, submitting, handleSubmit } = useForm({
    initialValues: {
      jobTitle: job.title,
      annualCompensation: String(job.salary ?? ''),
      employmentType: '',
      workLocation: job.location ?? '',
      joiningDate: '',
      acceptanceDeadline: '',
      additionalInstructions: '',
    },
    validate: validateOffer,
    onSubmit: onSave,
  })

  return (
    <form onSubmit={handleSubmit} noValidate className="space-y-5">
      <FormAlert message={formError} />
      <TextField label="Job title" {...field('jobTitle')} />
      <div className="grid gap-5 sm:grid-cols-2">
        <TextField
          label="Annual compensation (INR)"
          inputMode="decimal"
          hint="Rupees per year, such as 850000"
          {...field('annualCompensation')}
        />
        <SelectField
          label="Employment type"
          placeholder="Choose a type"
          options={Object.entries(EMPLOYMENT_TYPES)}
          {...field('employmentType')}
        />
        <TextField label="Work location" {...field('workLocation')} />
        <TextField label="Joining date" type="date" {...field('joiningDate')} />
        <TextField
          label="Acceptance deadline"
          type="datetime-local"
          hint="Indian time (IST). The student must answer before this moment."
          {...field('acceptanceDeadline')}
        />
      </div>
      <TextField
        label="Additional instructions"
        optional
        multiline
        rows={5}
        hint="Documents to bring, bond, probation, contact person"
        {...field('additionalInstructions')}
      />
      <p className="text-sm text-slate-600">
        The student is told at once. The terms cannot be changed after the release. To correct something, revoke the offer
        and release a new one.
      </p>
      <div className="flex justify-end gap-3 border-t border-slate-200 pt-5">
        <Link to={cancelTo} className={buttonClass('secondary')}>
          Cancel
        </Link>
        <Button type="submit" loading={submitting}>
          Release offer
        </Button>
      </div>
    </form>
  )
}
