import { rejectApplicant, selectApplicant, shortlistApplicant } from '../../api/applications'
import ConfirmAction from '../../components/ConfirmAction'
import { companyActionsFor } from '../../utils/applications'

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
    describe: (name) => `${name} will be counted as placed. Interviews still scheduled will be cancelled. This cannot be undone.`,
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
  const actions = companyActionsFor(applicant.status)
  if (actions.length === 0) return <span className="text-slate-500">Final</span>

  return (
    <div className="flex gap-2">
      {actions.map((key) => {
        const { run, label, variant, confirmLabel, success, describe } = ACTIONS[key]
        return (
          <ConfirmAction
            key={key}
            label={label}
            ariaLabel={`${label} ${applicant.studentName}`}
            variant={variant}
            title={`${label} ${applicant.studentName}?`}
            description={describe(applicant.studentName)}
            confirmLabel={confirmLabel}
            success={success}
            run={() => run(applicant.id)}
            onDone={onDone}
            onFailed={onFailed}
          />
        )
      })}
    </div>
  )
}
