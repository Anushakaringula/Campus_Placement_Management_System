import { useCallback } from 'react'
import { Navigate, useNavigate, useParams } from 'react-router'
import toast from 'react-hot-toast'
import { getRecruitment, updateRound } from '../../api/rounds'
import AsyncContent from '../../components/AsyncContent'
import Card from '../../components/Card'
import PageHeader from '../../components/PageHeader'
import { useFetch } from '../../hooks/useFetch'
import RoundForm from './RoundForm'

export default function EditRoundPage() {
  const { id, roundId } = useParams()
  const navigate = useNavigate()
  const request = useFetch(useCallback(() => getRecruitment(id), [id]))
  const processPath = `/company/jobs/${id}/rounds`

  const save = async (form) => {
    await updateRound(id, roundId, form)
    toast.success('Round updated')
    navigate(processPath, { replace: true })
  }

  return (
    <AsyncContent request={request} label="Loading round">
      {({ rounds, lockedReason }) => {
        const round = rounds.find((r) => String(r.id) === roundId)
        if (!round || !['PLANNED', 'OPEN'].includes(round.status)) return <Navigate to={processPath} replace />
        return (
          <>
            <PageHeader
              title={`Edit ${round.name}`}
              description={
                lockedReason
                  ? 'Only the schedule and the instructions can still be changed. Students are told about a changed date.'
                  : 'Students who are already shortlisted are told if you change a date.'
              }
            />
            <Card className="max-w-4xl">
              <RoundForm round={round} scheduleOnly={Boolean(lockedReason)} onSave={save} cancelTo={processPath} />
            </Card>
          </>
        )
      }}
    </AsyncContent>
  )
}
