import Button from '../../components/Button'
import FormAlert from '../../components/FormAlert'
import TextField from '../../components/TextField'
import { useForm } from '../../hooks/useForm'
import { validateProfile } from '../../utils/validation'

// Suggestions only: the backend accepts any branch name up to 50 characters.
const BRANCHES = ['CSE', 'ECE', 'EEE', 'Mechanical', 'Civil', 'Chemical', 'Metallurgy']

const toFormValues = (profile) => ({
  rollNumber: profile?.rollNumber ?? '',
  branch: profile?.branch ?? '',
  graduationYear: String(profile?.graduationYear ?? ''),
  cgpa: String(profile?.cgpa ?? ''),
  phoneNumber: profile?.phoneNumber ?? '',
})

export default function ProfileForm({ profile, name, email, onSave, onCancel }) {
  const verified = profile?.verificationStatus === 'VERIFIED'
  // The backend refuses changes to these fields too.
  const academic = verified ? { readOnly: true, hint: 'Locked after verification' } : {}

  let submitLabel = 'Create profile'
  if (profile) submitLabel = profile.verificationStatus === 'REJECTED' ? 'Save and resubmit' : 'Save changes'

  const { field, formError, submitting, handleSubmit } = useForm({
    initialValues: toFormValues(profile),
    validate: validateProfile,
    onSubmit: onSave,
  })

  return (
    <form onSubmit={handleSubmit} noValidate>
      <FormAlert message={formError} />
      <div className={`grid gap-5 sm:grid-cols-2 ${formError ? 'mt-5' : ''}`}>
        <TextField label="Name" value={name} readOnly hint="Set when you registered" />
        <TextField label="Email" value={email} readOnly hint="Set when you registered" />
        <TextField label="Roll number" autoComplete="off" hint="Saved in capital letters" {...academic} {...field('rollNumber')} />
        <TextField label="Branch" list="branch-options" autoComplete="off" {...academic} {...field('branch')} />
        <TextField
          label="Graduation year"
          inputMode="numeric"
          maxLength={4}
          placeholder="YYYY"
          {...academic}
          {...field('graduationYear')}
        />
        <TextField label="CGPA" inputMode="decimal" hint="Out of 10, up to 2 decimals" {...academic} {...field('cgpa')} />
        <TextField
          label="Phone number"
          type="tel"
          autoComplete="tel-national"
          optional
          hint="10 digits, without the country code"
          {...field('phoneNumber')}
        />
        <datalist id="branch-options">
          {BRANCHES.map((branch) => (
            <option key={branch} value={branch} />
          ))}
        </datalist>
      </div>
      <div className="mt-6 flex justify-end gap-3 border-t border-slate-200 pt-5">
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
