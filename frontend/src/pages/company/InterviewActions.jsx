import { Link } from 'react-router'
import { cancelInterview } from '../../api/interviews'
import ConfirmAction from '../../components/ConfirmAction'
import { buttonClass } from '../../components/buttonStyles'
import CompleteInterview from './CompleteInterview'

/** Shows only what the backend would accept now. `started` comes from the server's clock. */
export default function InterviewActions({ interview, onDone, onFailed }) {
  if (interview.status !== 'SCHEDULED') return <span className="text-sm text-slate-500">Final</span>
  const target = `${interview.roundName} for ${interview.studentName}`

  return (
    <div className="flex flex-wrap gap-2">
      {interview.started && <CompleteInterview interview={interview} onDone={onDone} onFailed={onFailed} />}
      <Link
        to={`/company/interviews/${interview.id}/edit`}
        aria-label={`Reschedule ${target}`}
        className={buttonClass('secondary')}
      >
        Reschedule
      </Link>
      <ConfirmAction
        label="Cancel"
        ariaLabel={`Cancel ${target}`}
        variant="secondary"
        title={`Cancel ${interview.roundName}?`}
        description={`${interview.studentName} will see that it is cancelled. This cannot be undone, but you can schedule the round again.`}
        confirmLabel="Cancel interview"
        success="Interview cancelled"
        run={() => cancelInterview(interview.id)}
        onDone={onDone}
        onFailed={onFailed}
      />
    </div>
  )
}
