import { useCallback } from 'react'
import { useParams } from 'react-router'
import { getJobRecruitment } from '../../api/rounds'
import AsyncContent from '../../components/AsyncContent'
import Card from '../../components/Card'
import DataTable from '../../components/DataTable'
import PageHeader from '../../components/PageHeader'
import RoundStatusBadge from '../../components/RoundStatusBadge'
import StatList from '../../components/StatList'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'
import { applicationStats } from '../../utils/applications'
import { formatDateTime } from '../../utils/format'
import { percent, ROUND_TYPES } from '../../utils/rounds'

const afterPublishing = (round, value) => (round.passed == null ? 'Not published' : value(round))

/** Eliminated: did not pass a mandatory round. An optional round eliminates nobody. */
const eliminated = (round) => (round.mandatory ? round.failed + round.absent : 0)
const decided = (round) => round.passed + round.failed + round.absent

const COLUMNS = [
  {
    heading: 'Round',
    render: (round) => (
      <>
        <p className="font-medium text-slate-900">
          {round.sequenceNumber}. {round.name}
        </p>
        <p className="text-xs text-slate-500">
          {ROUND_TYPES[round.type]}, {round.mandatory ? 'mandatory' : 'optional'}
        </p>
      </>
    ),
  },
  {
    heading: 'Status',
    render: (round) => (
      <>
        <RoundStatusBadge status={round.status} />
        {round.scheduledAt && <p className="mt-1 text-xs text-slate-500">{formatDateTime(round.scheduledAt)}</p>}
      </>
    ),
  },
  { heading: 'Candidates', align: 'right', render: (round) => String(round.candidates) },
  {
    heading: 'Attended',
    align: 'right',
    render: (round) => `${round.attended} (${percent(round.attended, round.attended + round.absent)})`,
  },
  { heading: 'Absent', align: 'right', render: (round) => String(round.absent) },
  { heading: 'Not recorded', align: 'right', render: (round) => String(round.notRecorded) },
  {
    heading: 'Qualified',
    align: 'right',
    render: (round) => afterPublishing(round, (r) => `${r.passed} (${percent(r.passed, decided(r))})`),
  },
  {
    heading: 'Eliminated',
    align: 'right',
    render: (round) => afterPublishing(round, (r) => `${eliminated(r)} (${percent(eliminated(r), decided(r))})`),
  },
]

export default function JobRecruitmentPage() {
  const { id } = useParams()
  const request = useFetch(useCallback(() => getJobRecruitment(id), [id]))

  return (
    <>
      <TextLink to="/tpo/recruitment" className="mb-4 inline-block text-sm">
        Back to recruitment progress
      </TextLink>
      <AsyncContent request={request} label="Loading rounds">
        {({ summary, rounds }) => (
          <>
            <PageHeader title={summary.jobTitle} description={summary.companyName} />
            <div className="space-y-5">
              <Card title="Applications">
                <StatList items={applicationStats(summary.applications)} />
              </Card>
              <section className="rounded-lg border border-slate-200 bg-white shadow-xs">
                <div className="border-b border-slate-200 px-5 py-4">
                  <h2 className="text-sm font-semibold text-slate-900">Rounds</h2>
                  <p className="mt-0.5 text-sm text-slate-500">
                    Attended counts everybody who was present, as a share of recorded attendance. Qualified and
                    eliminated appear after the company publishes the results.
                  </p>
                </div>
                <DataTable label="Rounds table" columns={COLUMNS} rows={rounds} />
              </section>
            </div>
          </>
        )}
      </AsyncContent>
    </>
  )
}
