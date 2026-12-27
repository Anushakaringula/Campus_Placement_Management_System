import { useNavigate, useParams } from 'react-router'
import toast from 'react-hot-toast'
import { addRound } from '../../api/rounds'
import Card from '../../components/Card'
import PageHeader from '../../components/PageHeader'
import RoundForm from './RoundForm'

export default function AddRoundPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const processPath = `/company/jobs/${id}/rounds`

  const save = async (form) => {
    await addRound(id, form)
    toast.success('Round added')
    navigate(processPath, { replace: true })
  }

  return (
    <>
      <PageHeader title="Add round" description="It is added at the end. You can change the order afterwards." />
      <Card className="max-w-4xl">
        <RoundForm onSave={save} cancelTo={processPath} />
      </Card>
    </>
  )
}
