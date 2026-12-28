import { Link } from 'react-router'
import Button from '../../components/Button'
import FormAlert from '../../components/FormAlert'
import TextField from '../../components/TextField'
import { buttonClass } from '../../components/buttonStyles'
import { useForm } from '../../hooks/useForm'
import { validateJob } from '../../utils/validation'
import DriveSelect from './DriveSelect'
import EligibilityFields from './EligibilityFields'

const toFormValues = (job) => ({
  title: job?.title ?? '',
  description: job?.description ?? '',
  location: job?.location ?? '',
  salary: String(job?.salary ?? ''),
  vacancies: String(job?.vacancies ?? ''),
  minimumCgpa: String(job?.minimumCgpa ?? ''),
  minimumTenthPercentage: String(job?.minimumTenthPercentage ?? ''),
  minimumPreDegreePercentage: String(job?.minimumPreDegreePercentage ?? ''),
  maximumActiveBacklogs: String(job?.maximumActiveBacklogs ?? ''),
  maximumTotalBacklogs: String(job?.maximumTotalBacklogs ?? ''),
  graduationYears: (job?.graduationYears ?? []).map(String),
  eligibleBranches: (job?.eligibleBranches ?? []).map(({ code }) => code),
  requiredSkills: job?.requiredSkills ?? [],
  applicationDeadline: job?.applicationDeadline ?? '',
  driveId: String(job?.drive?.id ?? ''),
})

export default function JobForm({ job, onSave, cancelTo }) {
  const { field, formError, submitting, handleSubmit } = useForm({
    initialValues: toFormValues(job),
    validate: validateJob,
    onSubmit: onSave,
  })

  return (
    <form onSubmit={handleSubmit} noValidate className="space-y-5">
      <FormAlert message={formError} />
      <TextField label="Job title" {...field('title')} />
      <TextField
        label="Description"
        multiline
        rows={8}
        hint="Role, responsibilities, skills and selection process. Needed to publish."
        {...field('description')}
      />
      <div className="grid gap-5 sm:grid-cols-2">
        <TextField label="Location" hint="Needed to publish" {...field('location')} />
        <TextField
          label="Annual salary (INR)"
          inputMode="decimal"
          hint="Rupees per year, such as 850000. Needed to publish."
          {...field('salary')}
        />
        <TextField
          label="Vacancies"
          inputMode="numeric"
          hint="How many people you want to hire. Needed to publish."
          {...field('vacancies')}
        />
        <TextField
          label="Application deadline"
          type="date"
          hint="Students can apply until the end of this day. Needed to publish."
          {...field('applicationDeadline')}
        />
        <DriveSelect current={job?.drive} {...field('driveId')} />
      </div>
      <EligibilityFields job={job} field={field} />
      <div className="flex justify-end gap-3 border-t border-slate-200 pt-5">
        <Link to={cancelTo} className={buttonClass('secondary')}>
          Cancel
        </Link>
        <Button type="submit" loading={submitting}>
          {job ? 'Save changes' : 'Save draft'}
        </Button>
      </div>
    </form>
  )
}
