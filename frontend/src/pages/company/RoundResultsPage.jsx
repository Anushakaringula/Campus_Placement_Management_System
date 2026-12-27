import { useCallback } from 'react'
import { Link, useParams } from 'react-router'
import { getRecruitment, getRoundCandidates, publishRound } from '../../api/rounds'
import AsyncContent from '../../components/AsyncContent'
import ConfirmAction from '../../components/ConfirmAction'
import NotFoundPage from '../NotFoundPage'
import PageHeader from '../../components/PageHeader'
import RoundSchedule from '../../components/RoundSchedule'
import RoundStatusBadge from '../../components/RoundStatusBadge'
import TextLink from '../../components/TextLink'
import { buttonClass } from '../../components/buttonStyles'
import { useFetch } from '../../hooks/useFetch'
import { RESULT_STATUSES } from '../../utils/rounds'
import RoundResultsTable from './RoundResultsTable'

/** Numbers from the saved rows, for the confirmation before publishing. */
function summary(candidates, mandatory) {
  const active = candidates.filter((c) => c.applicationStatus === 'SHORTLISTED')
  const count = (status) => active.filter((c) => c.status === status).length
  const numbers = ['PASSED', 'FAILED', 'ABSENT']
    .map((status) => `${count(status)} ${RESULT_STATUSES[status].label.toLowerCase()}`)
    .join(', ')
  const effect = mandatory
    ? 'Applications that did not pass will be rejected.'
    : 'This round is optional, so no application ends.'
  return `${numbers}. Students will be told their result. ${effect} Afterwards you can only correct one result at a time, with a reason.`
}

export default function RoundResultsPage() {
  const { id, roundId } = useParams()
  const request = useFetch(
    useCallback(
      () =>
        Promise.all([getRecruitment(id), getRoundCandidates(id, roundId)]).then(([{ jobTitle, rounds }, candidates]) => ({
          jobTitle,
          round: rounds.find((round) => String(round.id) === roundId),
          candidates,
        })),
      [id, roundId],
    ),
  )

  return (
    <>
      <TextLink to={`/company/jobs/${id}/rounds`} className="mb-4 inline-block text-sm">
        Back to all rounds
      </TextLink>
      <AsyncContent request={request} label="Loading candidates">
        {({ jobTitle, round, candidates }) => {
          if (!round) return <NotFoundPage />
          const undecided = candidates.filter(
            (c) => c.applicationStatus === 'SHORTLISTED' && ['PENDING', 'PRESENT'].includes(c.status),
          ).length
          return (
            <>
              <PageHeader
                title={round.name}
                description={jobTitle}
                action={
                  <div className="flex flex-wrap items-center gap-3">
                    <RoundStatusBadge status={round.status} />
                    {round.status === 'OPEN' && (
                      <Link to={`/company/jobs/${id}/rounds/${roundId}/import`} className={buttonClass('secondary')}>
                        Import results
                      </Link>
                    )}
                  </div>
                }
              />
              <div className="space-y-5">
                <div className="rounded-lg border border-slate-200 bg-white p-5 shadow-xs">
                  <RoundSchedule round={round} />
                </div>
                <RoundResultsTable
                  jobId={id}
                  round={round}
                  candidates={candidates}
                  onFailed={request.reload}
                  onSaved={(saved) => request.setData({ jobTitle, round, candidates: saved })}
                  renderPublish={(unsaved) =>
                    unsaved > 0 || undecided > 0 ? (
                      <p className="text-sm text-slate-600">
                        {unsaved > 0
                          ? 'Save your changes before publishing.'
                          : `To publish, every candidate needs a result. Still missing: ${undecided}.`}
                      </p>
                    ) : (
                      <ConfirmAction
                        label="Publish results"
                        title={`Publish the results of ${round.name}?`}
                        description={summary(candidates, round.mandatory)}
                        confirmLabel="Publish to students"
                        success="Results published"
                        run={() => publishRound(id, roundId)}
                        onDone={request.reload}
                        onFailed={request.reload}
                      />
                    )
                  }
                />
              </div>
            </>
          )
        }}
      </AsyncContent>
    </>
  )
}
