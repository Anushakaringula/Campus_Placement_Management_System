import { useCallback } from 'react'
import { Check, Clock, Minus, X } from 'lucide-react'
import { getMyRounds } from '../../api/rounds'
import AsyncContent from '../../components/AsyncContent'
import Badge from '../../components/Badge'
import RoundSchedule from '../../components/RoundSchedule'
import { useFetch } from '../../hooks/useFetch'
import { ROUND_TYPES, STUDENT_ROUND_STATES } from '../../utils/rounds'

const MARKS = {
  UPCOMING: [Clock, 'border border-slate-300 text-slate-500'],
  SCHEDULED: [Clock, 'bg-navy-800 text-white'],
  AWAITING_RESULT: [Clock, 'bg-navy-800 text-white'],
  PASSED: [Check, 'bg-green-700 text-white'],
  FAILED: [X, 'bg-red-700 text-white'],
  ABSENT: [X, 'bg-amber-700 text-white'],
  NOT_TAKEN: [Minus, 'border border-slate-300 text-slate-500'],
  NOT_HELD: [Minus, 'border border-slate-300 text-slate-500'],
  CANCELLED: [Minus, 'border border-slate-300 text-slate-500'],
}

/** Rounds with a published result of this student. */
const hasResult = ({ state }) => ['PASSED', 'FAILED', 'ABSENT'].includes(state)

/** The rounds of one application, in order. Shows nothing for a job without rounds. */
export default function RecruitmentTimeline({ applicationId }) {
  const request = useFetch(useCallback(() => getMyRounds(applicationId), [applicationId]))
  if (request.data?.length === 0) return null

  return (
    <section className="rounded-lg border border-slate-200 bg-white shadow-xs">
      <div className="border-b border-slate-200 px-5 py-4">
        <h2 className="text-sm font-semibold text-slate-900">Recruitment process</h2>
        {request.data && (
          <p className="mt-0.5 text-sm text-slate-500">
            {request.data.filter(hasResult).length} of {request.data.filter(({ state }) => state !== 'CANCELLED').length} rounds finished
          </p>
        )}
      </div>
      <AsyncContent request={request} label="Loading rounds">
        {(rounds) => (
          <ol className="divide-y divide-slate-200">
            {rounds.map((round) => {
              const [Icon, markClass] = MARKS[round.state]
              const { label, tone } = STUDENT_ROUND_STATES[round.state]
              return (
                <li key={round.id} className="flex gap-4 p-5">
                  <span className={`flex size-6 shrink-0 items-center justify-center rounded-full ${markClass}`}>
                    <Icon className="size-3.5" aria-hidden="true" />
                  </span>
                  <div className="min-w-0 flex-1 space-y-3">
                    <div className="flex flex-wrap items-start justify-between gap-2">
                      <div className="min-w-0">
                        <h3 className="text-sm font-semibold break-words text-slate-900">
                          {round.sequenceNumber}. {round.name}
                        </h3>
                        <p className="mt-0.5 text-sm text-slate-600">
                          {ROUND_TYPES[round.type]}, {round.mandatory ? 'mandatory' : 'optional'}
                          {round.replacement && ', repeats a cancelled round'}
                        </p>
                      </div>
                      <Badge tone={tone}>{label}</Badge>
                    </div>
                    {round.cancelReason && (
                      <p className="text-sm break-words text-slate-700">Reason: {round.cancelReason}</p>
                    )}
                    {!['NOT_TAKEN', 'NOT_HELD', 'CANCELLED'].includes(round.state) && <RoundSchedule round={round} />}
                  </div>
                </li>
              )
            })}
          </ol>
        )}
      </AsyncContent>
    </section>
  )
}
