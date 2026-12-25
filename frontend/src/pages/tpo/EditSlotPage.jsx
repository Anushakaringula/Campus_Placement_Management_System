import { useCallback } from 'react'
import { Navigate, useNavigate, useParams } from 'react-router'
import toast from 'react-hot-toast'
import { getSlot, updateSlot } from '../../api/slots'
import AsyncContent from '../../components/AsyncContent'
import Card from '../../components/Card'
import PageHeader from '../../components/PageHeader'
import { useFetch } from '../../hooks/useFetch'
import SlotForm from './SlotForm'

export default function EditSlotPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const request = useFetch(useCallback(() => getSlot(id), [id]))
  const detailsPath = `/tpo/slots/${id}`

  const save = async (form) => {
    await updateSlot(id, form)
    toast.success('Slot updated')
    navigate(detailsPath, { replace: true })
  }

  return (
    <AsyncContent request={request} label="Loading slot">
      {(slot) =>
        slot.status === 'AVAILABLE' ? (
          <>
            <PageHeader title="Edit slot" description="Only available slots can be edited." />
            <Card className="max-w-3xl">
              <SlotForm slot={slot} onSave={save} cancelTo={detailsPath} />
            </Card>
          </>
        ) : (
          <Navigate to={detailsPath} replace />
        )
      }
    </AsyncContent>
  )
}
