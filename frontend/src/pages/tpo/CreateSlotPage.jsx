import { useNavigate } from 'react-router'
import toast from 'react-hot-toast'
import { createSlot } from '../../api/slots'
import Card from '../../components/Card'
import PageHeader from '../../components/PageHeader'
import SlotForm from './SlotForm'

export default function CreateSlotPage() {
  const navigate = useNavigate()

  const save = async (form) => {
    const slot = await createSlot(form)
    toast.success('Slot created')
    navigate(`/tpo/slots/${slot.id}`, { replace: true })
  }

  return (
    <>
      <PageHeader
        title="Create slot"
        description="Companies can request the slot as soon as you create it. Slots cannot overlap."
      />
      <Card className="max-w-3xl">
        <SlotForm onSave={save} cancelTo="/tpo/slots" />
      </Card>
    </>
  )
}
