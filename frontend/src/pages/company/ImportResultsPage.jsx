import { useCallback } from 'react'
import { useNavigate, useParams } from 'react-router'
import { roundImport } from '../../api/imports'
import { getRecruitment } from '../../api/rounds'
import AsyncContent from '../../components/AsyncContent'
import CsvImport from '../../components/CsvImport'
import EmptyState from '../../components/EmptyState'
import PageHeader from '../../components/PageHeader'
import TextLink from '../../components/TextLink'
import { ClipboardCheck } from 'lucide-react'
import { useFetch } from '../../hooks/useFetch'
import NotFoundPage from '../NotFoundPage'

const COLUMNS = [
  ['roll_number', true, 'Already in the template. Do not change it.', '21CS001'],
  ['student_name', false, 'Already in the template. It shows when rows were mixed up.', 'Ravi Rao'],
  ['attendance', true, 'PRESENT or ABSENT', 'PRESENT'],
  ['result', true, 'PASSED or FAILED. Leave it empty if absent or not decided yet.', 'PASSED'],
  ['feedback', false, 'Internal. Students never see it. An empty cell keeps what is saved.', 'Clear answers'],
]

const SHOWN = [
  ['roll_number', 'Roll number'],
  ['student_name', 'Student'],
  ['attendance', 'Attendance'],
  ['result', 'Result'],
  ['feedback', 'Internal feedback'],
]

const results = (count) => (count === 1 ? '1 result' : `${count} results`)

const CONFIRM = {
  label: ({ valid }) => `Save ${results(valid)}`,
  title: ({ valid }) => `Save ${results(valid)}?`,
  description: () => 'Students are not told. They see their result only after you publish the round.',
  success: 'Results saved. They are not published yet.',
}

export default function ImportResultsPage() {
  const { id, roundId } = useParams()
  const navigate = useNavigate()
  const request = useFetch(useCallback(() => getRecruitment(id), [id]))
  const back = `/company/jobs/${id}/rounds/${roundId}`

  return (
    <>
      <TextLink to={back} className="mb-4 inline-block text-sm">
        Back to the round
      </TextLink>
      <AsyncContent request={request} label="Loading round">
        {({ jobTitle, rounds }) => {
          const round = rounds.find((one) => String(one.id) === roundId)
          if (!round) return <NotFoundPage />
          return (
            <>
              <PageHeader title={`Import results of ${round.name}`} description={jobTitle} />
              {round.status === 'OPEN' ? (
                <CsvImport
                  path={roundImport(id, roundId)}
                  name={`round-${roundId}`}
                  limits="The template has one row for every candidate still in the process. Up to 1,000 rows and 1 MB, saved as CSV UTF-8."
                  columns={COLUMNS}
                  shown={SHOWN}
                  confirm={CONFIRM}
                  onImported={() => navigate(back)}
                />
              ) : (
                <EmptyState
                  icon={ClipboardCheck}
                  title="This round is not open"
                  description="Results can be imported only while a round is open."
                />
              )}
            </>
          )
        }}
      </AsyncContent>
    </>
  )
}
