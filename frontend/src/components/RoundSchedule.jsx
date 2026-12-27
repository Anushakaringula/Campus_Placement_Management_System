import { ExternalLink } from 'lucide-react'
import { formatDateTime } from '../utils/format'
import { INTERVIEW_MODES } from '../utils/interviews'

function Place({ round }) {
  if (round.mode === 'OFFLINE') return round.venue
  // The backend sends the link to the company, and to students who are invited.
  if (!round.meetingLink) return 'Online'
  return (
    <a
      href={round.meetingLink}
      target="_blank"
      rel="noopener noreferrer"
      aria-label={`Open the link for ${round.name}`}
      className="inline-flex items-center gap-1 font-medium text-navy-700 underline-offset-4 hover:underline"
    >
      Open link
      <ExternalLink className="size-3.5" aria-hidden="true" />
    </a>
  )
}

/** Date, mode, place and instructions of a round, for the company and for students. */
export default function RoundSchedule({ round }) {
  const undecided = round.usesInterviews ? 'Each candidate gets their own time' : 'Not decided yet'
  const items = [
    ['Date and time', round.scheduledAt ? formatDateTime(round.scheduledAt) : undecided],
    ...(round.mode
      ? [
          ['Mode', INTERVIEW_MODES[round.mode]],
          [round.mode === 'ONLINE' ? 'Link' : 'Venue', <Place key="place" round={round} />],
        ]
      : []),
  ]

  return (
    <div className="space-y-3 text-sm">
      <dl className="flex flex-wrap gap-x-8 gap-y-3">
        {items.map(([label, value]) => (
          <div key={label} className="min-w-0">
            <dt className="text-xs text-slate-500">{label}</dt>
            <dd className="mt-0.5 break-words text-slate-900">{value}</dd>
          </div>
        ))}
      </dl>
      {round.instructions && (
        <div>
          <p className="text-xs text-slate-500">Instructions</p>
          <p className="mt-0.5 break-words whitespace-pre-line text-slate-900">{round.instructions}</p>
        </div>
      )}
    </div>
  )
}
