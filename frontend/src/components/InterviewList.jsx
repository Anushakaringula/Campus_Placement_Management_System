import { formatDateTime } from '../utils/format'
import { INTERVIEW_MODES } from '../utils/interviews'
import InterviewPlace from './InterviewPlace'
import InterviewStatusBadge from './InterviewStatusBadge'

/**
 * Interview rounds as a list. `renderSubtitle` and `renderActions` are optional.
 * Feedback appears only if the backend sent it, which it does only for the company.
 */
export default function InterviewList({ interviews, renderSubtitle, renderActions }) {
  return (
    <ul className="divide-y divide-slate-200">
      {interviews.map((interview) => (
        <li key={interview.id} className="space-y-3 p-5">
          <div className="flex items-start justify-between gap-4">
            <div className="min-w-0">
              <h3 className="text-sm font-semibold break-words text-slate-900">{interview.roundName}</h3>
              {renderSubtitle && <p className="mt-0.5 text-sm break-words text-slate-600">{renderSubtitle(interview)}</p>}
            </div>
            <InterviewStatusBadge status={interview.status} />
          </div>
          <dl className="flex flex-wrap gap-x-8 gap-y-3 text-sm">
            {[
              ['Date and time', formatDateTime(interview.scheduledAt)],
              ['Duration', `${interview.durationMinutes ?? 60} minutes`],
              ['Mode', INTERVIEW_MODES[interview.mode]],
              [interview.mode === 'ONLINE' ? 'Meeting' : 'Venue', <InterviewPlace key="place" interview={interview} />],
            ].map(([label, value]) => (
              <div key={label} className="min-w-0">
                <dt className="text-xs text-slate-500">{label}</dt>
                <dd className="mt-0.5 break-words text-slate-900">{value}</dd>
              </div>
            ))}
          </dl>
          {interview.feedback && (
            <div className="text-sm">
              <p className="text-xs text-slate-500">Internal feedback, visible only to your company</p>
              <p className="mt-0.5 break-words whitespace-pre-line text-slate-900">{interview.feedback}</p>
            </div>
          )}
          {renderActions?.(interview)}
        </li>
      ))}
    </ul>
  )
}
