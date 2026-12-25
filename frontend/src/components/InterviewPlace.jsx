import { ExternalLink } from 'lucide-react'

/** The venue, or a link to join. The link is shown only while the interview is scheduled. */
export default function InterviewPlace({ interview }) {
  if (interview.mode === 'OFFLINE') return interview.venue
  if (interview.status !== 'SCHEDULED') return 'Online meeting'
  return (
    <a
      href={interview.meetingLink}
      target="_blank"
      rel="noopener noreferrer"
      aria-label={`Join meeting for ${interview.roundName}`}
      className="inline-flex items-center gap-1 font-medium text-navy-700 underline-offset-4 hover:underline"
    >
      Join meeting
      <ExternalLink className="size-3.5" aria-hidden="true" />
    </a>
  )
}
