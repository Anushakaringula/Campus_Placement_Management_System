import Button from '../../components/Button'
import FormAlert from '../../components/FormAlert'
import SelectField from '../../components/SelectField'
import TextField from '../../components/TextField'
import { useForm } from '../../hooks/useForm'
import { DEGREES, PRE_DEGREE_QUALIFICATIONS } from '../../utils/profile'
import { validateProfile } from '../../utils/validation'
import BranchSelect from './BranchSelect'

const ACADEMIC_FIELDS = [
  'rollNumber',
  'branch',
  'graduationYear',
  'cgpa',
  'degree',
  'tenthPercentage',
  'preDegreeQualification',
  'preDegreePercentage',
  'activeBacklogs',
  'totalBacklogs',
]

const toFormValues = (profile) =>
  Object.fromEntries([...ACADEMIC_FIELDS, 'phoneNumber'].map((name) => [name, String(profile?.[name] ?? '')]))

export default function ProfileForm({ profile, name, email, onSave, onCancel }) {
  const saved = toFormValues(profile)
  const { field, formError, submitting, handleSubmit } = useForm({
    initialValues: saved,
    validate: validateProfile,
    onSubmit: onSave,
  })

  const verified = profile?.verificationStatus === 'VERIFIED'
  // A branch from before the standard list counts as missing. The backend applies the same rules.
  const isMissing = (key) => (key === 'branch' ? !profile?.branchName : !saved[key])
  const canAddDetails = verified && ACADEMIC_FIELDS.some(isMissing)
  const addsDetails = verified && ACADEMIC_FIELDS.some((key) => field(key).value.trim() !== saved[key])

  /** Props for a field that the TPO verifies. Inputs lock with readOnly. A select has no such attribute. */
  const academic = (key, lock = { readOnly: true }) => ({
    ...field(key),
    ...(verified && !isMissing(key) && { ...lock, hint: 'Locked after verification' }),
  })
  const select = (key) => academic(key, { disabled: true })

  let submitLabel = 'Create profile'
  if (profile) submitLabel = profile.verificationStatus === 'REJECTED' ? 'Save and resubmit' : 'Save changes'
  if (addsDetails) submitLabel = 'Save and send for review'

  return (
    <form onSubmit={handleSubmit} noValidate className="space-y-5">
      <FormAlert message={formError} />
      {canAddDetails && (
        <p className="rounded-md border border-amber-200 bg-amber-50 px-3 py-2.5 text-sm text-amber-800">
          You can add the details that are still empty. Your profile then goes back to the placement office, and you
          cannot apply for jobs until it is verified again. Applications you already sent are not affected. Changing
          only your phone number needs no review.
        </p>
      )}
      <div className="grid gap-5 sm:grid-cols-2">
        <TextField label="Name" value={name} readOnly hint="Set when you registered" />
        <TextField label="Email" value={email} readOnly hint="Set when you registered" />
        <TextField label="Roll number" autoComplete="off" hint="Saved in capital letters" {...academic('rollNumber')} />
        <BranchSelect profile={profile} {...select('branch')} />
        <SelectField
          label="Degree"
          optional
          placeholder="Choose your degree"
          options={Object.entries(DEGREES)}
          {...select('degree')}
        />
        <TextField
          label="Graduation year"
          inputMode="numeric"
          maxLength={4}
          placeholder="YYYY"
          {...academic('graduationYear')}
        />
        <TextField label="CGPA" inputMode="decimal" hint="Out of 10, up to 2 decimals" {...academic('cgpa')} />
        <TextField
          label="10th percentage"
          optional
          inputMode="decimal"
          hint="Out of 100, as your marks memo states it"
          {...academic('tenthPercentage')}
        />
        <SelectField
          label="After 10th you completed"
          optional
          placeholder="Choose one"
          options={Object.entries(PRE_DEGREE_QUALIFICATIONS)}
          hint="Choose the one you completed before your degree"
          {...select('preDegreeQualification')}
        />
        <TextField
          label="Percentage in that qualification"
          optional
          inputMode="decimal"
          hint="Out of 100"
          {...academic('preDegreePercentage')}
        />
        <TextField
          label="Active backlogs"
          optional
          inputMode="numeric"
          hint="Subjects you have not cleared yet. Enter 0 if none."
          {...academic('activeBacklogs')}
        />
        <TextField
          label="Total backlogs"
          optional
          inputMode="numeric"
          hint="All backlogs you ever had, including cleared ones"
          {...academic('totalBacklogs')}
        />
        <TextField
          label="Phone number"
          type="tel"
          autoComplete="tel-national"
          optional
          hint="10 digits, without the country code"
          {...field('phoneNumber')}
        />
      </div>
      <p className="text-xs text-slate-500">A missing optional detail matters only for jobs that ask for it.</p>
      <div className="flex justify-end gap-3 border-t border-slate-200 pt-5">
        {onCancel && (
          <Button variant="secondary" onClick={onCancel} disabled={submitting}>
            Cancel
          </Button>
        )}
        <Button type="submit" loading={submitting}>
          {submitLabel}
        </Button>
      </div>
    </form>
  )
}
