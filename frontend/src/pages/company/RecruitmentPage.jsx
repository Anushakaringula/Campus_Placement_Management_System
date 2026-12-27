import { useCallback, useState } from 'react'
import { Link, useParams } from 'react-router'
import toast from 'react-hot-toast'
import { ArrowDown, ArrowUp, ListOrdered, Plus } from 'lucide-react'
import { cancelRound, deleteRound, getRecruitment, openRound, reorderRounds } from '../../api/rounds'
import AsyncContent from '../../components/AsyncContent'
import Badge from '../../components/Badge'
import Button from '../../components/Button'
import ConfirmAction from '../../components/ConfirmAction'
import EmptyState from '../../components/EmptyState'
import FormAction from '../../components/FormAction'
import PageHeader from '../../components/PageHeader'
import RoundSchedule from '../../components/RoundSchedule'
import RoundStatusBadge from '../../components/RoundStatusBadge'
import SelectField from '../../components/SelectField'
import StatList from '../../components/StatList'
import TextField from '../../components/TextField'
import TextLink from '../../components/TextLink'
import { buttonClass } from '../../components/buttonStyles'
import { useFetch } from '../../hooks/useFetch'
import { getErrorMessage } from '../../utils/errors'
import { ROUND_TYPES, roundStats } from '../../utils/rounds'

function OpenRound({ jobId, round, request }) {
  if (round.openProblem) return <p className="text-sm text-slate-600">Cannot be opened yet. {round.openProblem}.</p>
  if (round.eligible === 0) {
    return <p className="text-sm text-slate-600">Cannot be opened yet. No shortlisted applicant can take part.</p>
  }
  const candidates = round.eligible === 1 ? '1 applicant' : `${round.eligible} applicants`
  return (
    <ConfirmAction
      label="Open round"
      ariaLabel={`Open ${round.name}`}
      title={`Open ${round.name}?`}
      description={`${candidates} will be invited and told the schedule. After this, rounds can no longer be added, removed or reordered.`}
      confirmLabel="Open and invite"
      success="Round opened"
      run={() => openRound(jobId, round.id)}
      onDone={request.setData}
      onFailed={request.reload}
    />
  )
}

function CancelRound({ jobId, round, request }) {
  return (
    <FormAction
      label="Cancel round"
      ariaLabel={`Cancel ${round.name}`}
      variant="secondary"
      title={`Cancel ${round.name}?`}
      description={
        round.mandatory
          ? 'Nobody gets a result, and nobody is rejected. Because this round is mandatory, the same round is added again without a date. Set a new date and open it to invite the candidates.'
          : 'Nobody gets a result, and nobody is rejected. Interviews still scheduled in this round are cancelled.'
      }
      confirmLabel="Cancel this round"
      cancelLabel="Keep round"
      success="Round cancelled"
      initialValues={{ reason: '', replace: round.mandatory ? 'true' : 'false' }}
      validate={({ reason }) => (reason.trim() ? {} : { reason: 'Enter a reason' })}
      run={(values) => cancelRound(jobId, round.id, values)}
      onDone={request.setData}
      onFailed={request.reload}
    >
      {(field) => (
        <>
          <TextField label="Reason" multiline rows={3} maxLength={500} hint="The candidates will read it." {...field('reason')} />
          {!round.mandatory && (
            <SelectField
              label="Hold it again later?"
              options={[
                ['false', 'No'],
                ['true', 'Yes, add the same round again'],
              ]}
              {...field('replace')}
            />
          )}
        </>
      )}
    </FormAction>
  )
}

function RoundItem({ jobId, round, editable, first, last, moving, onMove, request }) {
  const path = `/company/jobs/${jobId}/rounds/${round.id}`

  return (
    <li className="space-y-4 rounded-lg border border-slate-200 bg-white p-5 shadow-xs">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <h2 className="text-sm font-semibold break-words text-slate-900">
            {round.sequenceNumber}. {round.name}
          </h2>
          <p className="mt-0.5 text-sm text-slate-600">
            {ROUND_TYPES[round.type]}
            {round.replacement && ', repeats a cancelled round'}
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          <Badge tone={round.mandatory ? 'info' : 'neutral'}>{round.mandatory ? 'Mandatory' : 'Optional'}</Badge>
          <RoundStatusBadge status={round.status} />
        </div>
      </div>
      {round.cancelReason && <p className="text-sm break-words text-slate-700">Reason: {round.cancelReason}</p>}
      <RoundSchedule round={round} />
      {['OPEN', 'PUBLISHED'].includes(round.status) && <StatList items={roundStats(round.counts)} />}
      <div className="flex flex-wrap items-center gap-2 border-t border-slate-200 pt-4">
        {round.openedAt && (
          <Link to={path} aria-label={`Candidates of ${round.name}${round.status === 'CANCELLED' ? ' (cancelled)' : ''}`} className={buttonClass()}>
            {round.status === 'OPEN' ? 'Record results' : 'View results'}
          </Link>
        )}
        {round.status === 'PLANNED' && <OpenRound jobId={jobId} round={round} request={request} />}
        {['PLANNED', 'OPEN'].includes(round.status) && (
          <Link to={`${path}/edit`} aria-label={`Edit ${round.name}`} className={buttonClass('secondary')}>
            Edit
          </Link>
        )}
        {round.status === 'OPEN' && <CancelRound jobId={jobId} round={round} request={request} />}
        {editable && (
          <>
            <Button variant="secondary" aria-label={`Move ${round.name} up`} disabled={first || moving} onClick={() => onMove(-1)}>
              <ArrowUp className="size-4" aria-hidden="true" />
            </Button>
            <Button variant="secondary" aria-label={`Move ${round.name} down`} disabled={last || moving} onClick={() => onMove(1)}>
              <ArrowDown className="size-4" aria-hidden="true" />
            </Button>
            <ConfirmAction
              label="Delete"
              ariaLabel={`Delete ${round.name}`}
              variant="secondary"
              title={`Delete ${round.name}?`}
              description="The round is removed from the process. No candidate has taken part in it."
              confirmLabel="Delete round"
              success="Round deleted"
              run={() => deleteRound(jobId, round.id)}
              onDone={request.setData}
              onFailed={request.reload}
            />
          </>
        )}
      </div>
    </li>
  )
}

export default function RecruitmentPage() {
  const { id } = useParams()
  const request = useFetch(useCallback(() => getRecruitment(id), [id]))
  const [moving, setMoving] = useState(false)

  const move = async (rounds, index, step) => {
    const ids = rounds.map((round) => round.id)
    ;[ids[index], ids[index + step]] = [ids[index + step], ids[index]]
    setMoving(true)
    try {
      request.setData(await reorderRounds(id, ids))
    } catch (error) {
      if (error.response?.status !== 401) toast.error(getErrorMessage(error))
      request.reload()
    } finally {
      setMoving(false)
    }
  }

  return (
    <>
      <TextLink to={`/company/jobs/${id}`} className="mb-4 inline-block text-sm">
        Back to job
      </TextLink>
      <AsyncContent request={request} label="Loading rounds">
        {({ jobTitle, lockedReason, rounds }) => {
          const editable = !lockedReason
          const add = (
            <Link to={`/company/jobs/${id}/rounds/new`} className={buttonClass()}>
              <Plus className="size-4" aria-hidden="true" />
              Add round
            </Link>
          )
          return (
            <>
              <PageHeader title="Recruitment rounds" description={jobTitle} action={editable && rounds.length > 0 && add} />
              {lockedReason && <p className="mb-5 max-w-4xl text-sm text-slate-600">{lockedReason}.</p>}
              {rounds.length === 0 ? (
                <div className="max-w-4xl rounded-lg border border-slate-200 bg-white shadow-xs">
                  <EmptyState
                    icon={ListOrdered}
                    title="No rounds"
                    description="Rounds are optional. Without them you shortlist, interview and select applicants directly. With them, an applicant can be selected only after passing every mandatory round."
                    action={editable && add}
                  />
                </div>
              ) : (
                <ol className="max-w-4xl space-y-4">
                  {rounds.map((round, index) => (
                    <RoundItem
                      key={round.id}
                      jobId={id}
                      round={round}
                      editable={editable}
                      first={index === 0}
                      last={index === rounds.length - 1}
                      moving={moving}
                      onMove={(step) => move(rounds, index, step)}
                      request={request}
                    />
                  ))}
                </ol>
              )}
            </>
          )
        }}
      </AsyncContent>
    </>
  )
}
