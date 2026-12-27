import { useState } from 'react'
import { Link } from 'react-router'
import toast from 'react-hot-toast'
import { SearchX, UsersRound } from 'lucide-react'
import { getRoundCandidates, saveRoundResults } from '../../api/rounds'
import ApplicationStatusBadge from '../../components/ApplicationStatusBadge'
import Badge from '../../components/Badge'
import Button from '../../components/Button'
import DataTable from '../../components/DataTable'
import EmptyState from '../../components/EmptyState'
import FormAlert from '../../components/FormAlert'
import InterviewStatusBadge from '../../components/InterviewStatusBadge'
import ListToolbar from '../../components/ListToolbar'
import SelectFilter from '../../components/SelectFilter'
import TextLink from '../../components/TextLink'
import { buttonClass } from '../../components/buttonStyles'
import { getErrorMessage } from '../../utils/errors'
import { formatDateTime } from '../../utils/format'
import { matchesSearch } from '../../utils/jobs'
import { RESULT_OPTIONS, RESULT_STATUSES } from '../../utils/rounds'
import ResultCorrection from './ResultCorrection'

const CONTROL = 'rounded-md border border-slate-300 bg-white px-2 py-1.5 text-sm text-slate-900 focus:outline-2 focus:outline-navy-600'

function ResultBadge({ status }) {
  const { label, tone } = RESULT_STATUSES[status]
  return <Badge tone={tone}>{label}</Badge>
}

/**
 * Attendance and results of one round. Changes stay on the page until "Save", and saving tells nobody.
 * renderPublish(unsavedCount) renders what is needed to publish them.
 */
export default function RoundResultsTable({ jobId, round, candidates, onSaved, onFailed, renderPublish }) {
  const [query, setQuery] = useState('')
  const [status, setStatus] = useState('')
  const [chosen, setChosen] = useState([])
  // applicationId -> { status, feedback }, only for rows that were edited.
  const [edits, setEdits] = useState({})
  const [error, setError] = useState('')
  const [saving, setSaving] = useState(false)

  const open = round.status === 'OPEN'
  const canEdit = (c) => open && c.applicationStatus === 'SHORTLISTED'
  const current = (c) => ({ status: c.status, feedback: c.feedback ?? '', ...edits[c.applicationId] })
  const isChanged = (c) => {
    const now = current(c)
    return canEdit(c) && (now.status !== c.status || now.feedback.trim() !== (c.feedback ?? ''))
  }

  const rows = candidates.map((c) => ({ ...c, id: c.applicationId }))
  const matches = rows.filter(
    (c) => matchesSearch(c, ['studentName', 'rollNumber'], query) && (!status || current(c).status === status),
  )
  const editable = matches.filter(canEdit)
  // Only rows that are visible now, so a hidden one is never changed by accident.
  const selected = editable.filter((c) => chosen.includes(c.id))
  const changed = rows.filter(isChanged)

  const edit = (ids, change) =>
    setEdits((all) => ({ ...all, ...Object.fromEntries(ids.map((id) => [id, { ...all[id], ...change }])) }))

  const save = async () => {
    setSaving(true)
    setError('')
    try {
      const saved = await saveRoundResults(
        jobId,
        round.id,
        changed.map((c) => {
          const now = current(c)
          return { applicationId: c.id, status: now.status, feedback: now.feedback.trim() || null, version: c.version }
        }),
      )
      setEdits({})
      setChosen([])
      onSaved(saved)
      toast.success(changed.length === 1 ? 'Result saved' : `${changed.length} results saved`)
    } catch (failure) {
      setError(getErrorMessage(failure))
      // Loads the newest rows. The edits stay, so nothing typed is lost.
      if (failure.response?.status === 409) {
        try {
          onSaved(await getRoundCandidates(jobId, round.id))
        } catch {
          // The message above already explains the first problem.
        }
      }
    } finally {
      setSaving(false)
    }
  }

  const columns = [
    ...(open
      ? [
          {
            heading: (
              <input
                type="checkbox"
                aria-label="Choose all shown candidates"
                checked={editable.length > 0 && selected.length === editable.length}
                disabled={editable.length === 0}
                onChange={(event) => setChosen(event.target.checked ? editable.map((c) => c.id) : [])}
                className="size-4 accent-navy-700"
              />
            ),
            key: 'choose',
            render: (c) => (
              <input
                type="checkbox"
                aria-label={`Choose ${c.studentName}`}
                checked={selected.some(({ id }) => id === c.id)}
                disabled={!canEdit(c)}
                onChange={(event) =>
                  setChosen((ids) => (event.target.checked ? [...ids, c.id] : ids.filter((id) => id !== c.id)))
                }
                className="size-4 accent-navy-700"
              />
            ),
          },
        ]
      : []),
    {
      heading: 'Student',
      render: (c) => (
        <>
          <TextLink to={`/company/applications/${c.id}`}>{c.studentName}</TextLink>
          <p className="text-xs text-slate-500">
            {c.rollNumber}, {c.branch}
          </p>
        </>
      ),
    },
    ...(round.usesInterviews
      ? [
          {
            heading: 'Interviews',
            render: (c) => (
              <div className="space-y-1.5">
                {c.interviews.map((interview) => (
                  <p key={interview.id} className="flex items-center gap-2">
                    {formatDateTime(interview.scheduledAt)}
                    <InterviewStatusBadge status={interview.status} />
                  </p>
                ))}
                {canEdit(c) && (
                  <Link
                    to={
                      c.interviews.length > 0
                        ? `/company/applications/${c.id}`
                        : `/company/applications/${c.id}/interviews/new?round=${encodeURIComponent(round.name)}`
                    }
                    aria-label={`${c.interviews.length > 0 ? 'Manage interviews of' : 'Schedule interview for'} ${c.studentName}`}
                    className={buttonClass('secondary')}
                  >
                    {c.interviews.length > 0 ? 'Manage' : 'Schedule'}
                  </Link>
                )}
                {!canEdit(c) && c.interviews.length === 0 && 'None'}
              </div>
            ),
          },
        ]
      : []),
    {
      heading: 'Result',
      render: (c) =>
        canEdit(c) ? (
          <div className="flex items-center gap-2">
            <select
              aria-label={`Result of ${c.studentName}`}
              value={current(c).status}
              onChange={(event) => edit([c.id], { status: event.target.value })}
              className={CONTROL}
            >
              {RESULT_OPTIONS.map(([value, label]) => (
                <option key={value} value={value}>
                  {label}
                </option>
              ))}
            </select>
            {isChanged(c) && <span className="text-xs text-amber-700">Not saved</span>}
          </div>
        ) : (
          <div className="flex flex-col items-start gap-1.5">
            <ResultBadge status={c.status} />
            {c.corrections.map((correction) => (
              <p key={correction.correctedAt} className="w-64 text-xs break-words whitespace-normal text-slate-500">
                {formatDateTime(correction.correctedAt)}: {RESULT_STATUSES[correction.from].label} to{' '}
                {RESULT_STATUSES[correction.to].label}. {correction.reason}
              </p>
            ))}
            {round.status === 'PUBLISHED' && (
              <ResultCorrection jobId={jobId} round={round} candidate={c} onDone={onSaved} onFailed={onFailed} />
            )}
          </div>
        ),
    },
    {
      heading: 'Internal feedback',
      render: (c) =>
        canEdit(c) ? (
          <input
            type="text"
            aria-label={`Feedback for ${c.studentName}`}
            maxLength={2000}
            value={current(c).feedback}
            onChange={(event) => edit([c.id], { feedback: event.target.value })}
            className={`${CONTROL} w-64`}
          />
        ) : (
          c.feedback && <p className="max-w-md break-words whitespace-pre-line">{c.feedback}</p>
        ),
    },
    { heading: 'Application', render: (c) => <ApplicationStatusBadge status={c.applicationStatus} /> },
  ]

  return (
    <section className="rounded-lg border border-slate-200 bg-white shadow-xs">
      {candidates.length === 0 ? (
        <EmptyState
          icon={UsersRound}
          title="No candidates"
          description="Shortlisted applicants appear here when the round is opened."
        />
      ) : (
        <>
          <ListToolbar
            label="Search candidates"
            placeholder="Search name or roll number"
            query={query}
            onQueryChange={setQuery}
            shown={matches.length}
            total={candidates.length}
          >
            <SelectFilter label="Filter by result" allLabel="All results" options={RESULT_OPTIONS} value={status} onChange={setStatus} />
          </ListToolbar>
          {open && (
            <div className="flex flex-wrap items-center gap-2 border-b border-slate-200 px-4 py-3">
              <p className="mr-1 text-sm text-slate-700">
                {selected.length === 0 ? 'Choose candidates to mark several at once:' : `${selected.length} chosen. Mark as:`}
              </p>
              {RESULT_OPTIONS.map(([value, label]) => (
                <Button
                  key={value}
                  variant="secondary"
                  aria-label={`Mark chosen as ${label}`}
                  disabled={selected.length === 0}
                  onClick={() => {
                    edit(selected.map((c) => c.id), { status: value })
                    setChosen([])
                  }}
                >
                  {label}
                </Button>
              ))}
            </div>
          )}
          {matches.length > 0 ? (
            <DataTable label="Candidates table" columns={columns} rows={matches} />
          ) : (
            <EmptyState icon={SearchX} title="No matching candidates" description="Try another search or filter." />
          )}
          {open && (
            <div className="space-y-3 border-t border-slate-200 p-4">
              <FormAlert message={error} />
              <p className="text-sm text-slate-600">
                Saving tells nobody. Students see their result only after you publish it, and never the feedback.
              </p>
              <div className="flex flex-wrap items-center gap-3">
                <Button onClick={save} loading={saving} disabled={changed.length === 0}>
                  {changed.length > 0 ? `Save changes (${changed.length})` : 'Save changes'}
                </Button>
                {changed.length > 0 && (
                  <Button variant="secondary" disabled={saving} onClick={() => setEdits({})}>
                    Discard
                  </Button>
                )}
                {renderPublish(changed.length)}
              </div>
            </div>
          )}
        </>
      )}
    </section>
  )
}
