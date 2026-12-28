import { rejectApplicant, selectApplicant, shortlistApplicant } from '../../api/applications'
import ConfirmAction from '../../components/ConfirmAction'
import FormAction from '../../components/FormAction'
import TextField from '../../components/TextField'
import { companyActionsFor } from '../../utils/applications'
import { validateApplicantRejection } from '../../utils/validation'

const ACTIONS = {
  shortlist: {
    run: shortlistApplicant,
    label: 'Shortlist',
    variant: 'primary',
    confirmLabel: 'Shortlist applicant',
    success: 'Applicant shortlisted',
    describe: (name) => `${name} will see that they are shortlisted.`,
  },
  select: {
    run: selectApplicant,
    label: 'Select',
    variant: 'primary',
    confirmLabel: 'Select applicant',
    success: 'Applicant selected',
    describe: (name) => `${name} will be told. Interviews still scheduled will be cancelled. This cannot be undone.`,
  },
  reject: {
    run: rejectApplicant,
    label: 'Reject',
    variant: 'secondary',
    confirmLabel: 'Reject applicant',
    success: 'Applicant rejected',
    describe: (name) => `${name} will see that they were not selected. Interviews still scheduled will be cancelled. This cannot be undone.`,
  },
}

export default function ApplicantActions({ applicant, onDone, onFailed }) {
  const actions = companyActionsFor(applicant)
  if (actions.length === 0) return <span className="text-slate-500">Final</span>

  return (
    <div className="flex gap-2">
      {actions.map((key) => {
        const { run, label, variant, confirmLabel, success, describe } = ACTIONS[key]
        const dialog = {
          label,
          ariaLabel: `${label} ${applicant.studentName}`,
          variant,
          title: `${label} ${applicant.studentName}?`,
          description: describe(applicant.studentName),
          confirmLabel,
          success,
          onDone,
          onFailed,
        }
        if (key !== 'reject') return <ConfirmAction key={key} {...dialog} run={() => run(applicant.id)} />
        return (
          <FormAction
            key={key}
            {...dialog}
            initialValues={{ reason: '' }}
            validate={validateApplicantRejection}
            run={({ reason }) => run(applicant.id, reason)}
          >
            {(field) => (
              <TextField
                label="Reason"
                multiline
                rows={3}
                maxLength={500}
                hint="For your team and the placement office. The student does not see it."
                {...field('reason')}
              />
            )}
          </FormAction>
        )
      })}
    </div>
  )
}
