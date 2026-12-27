import { selectApplicants, shortlistApplicants } from '../../api/applications'
import ConfirmAction from '../../components/ConfirmAction'

const countOf = (applicants) => (applicants.length === 1 ? '1 applicant' : `${applicants.length} applicants`)

/** Shortlists or selects the chosen applicants of one job in one step. Each button takes those it fits. */
export default function BulkApplicantActions({ jobId, applicants, onDone, onFailed }) {
  const applied = applicants.filter((a) => a.status === 'APPLIED')
  const ready = applicants.filter((a) => a.readyToSelect)

  if (applicants.length === 0) {
    return (
      <p className="text-sm text-slate-600">
        Choose applicants to shortlist or select several at once. Shortlisted applicants can be chosen after passing
        every mandatory round.
      </p>
    )
  }

  return (
    <div className="flex flex-wrap gap-2">
      {applied.length > 0 && (
        <ConfirmAction
          label={`Shortlist ${countOf(applied)}`}
          title={`Shortlist ${countOf(applied)}?`}
          description="They will see that they are shortlisted. If one of them cannot be shortlisted, nobody is."
          confirmLabel="Shortlist all"
          success={`${countOf(applied)} shortlisted`}
          run={() => shortlistApplicants(jobId, applied.map((a) => a.id))}
          onDone={onDone}
          onFailed={onFailed}
        />
      )}
      {ready.length > 0 && (
        <ConfirmAction
          label={`Select ${countOf(ready)}`}
          title={`Select ${countOf(ready)}?`}
          description="They will be told. Interviews still scheduled will be cancelled. If one of them cannot be selected, nobody is. This cannot be undone."
          confirmLabel="Select all"
          success={`${countOf(ready)} selected`}
          run={() => selectApplicants(jobId, ready.map((a) => a.id))}
          onDone={onDone}
          onFailed={onFailed}
        />
      )}
    </div>
  )
}
