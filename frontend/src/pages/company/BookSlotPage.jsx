import { Link, useNavigate, useParams } from 'react-router'
import toast from 'react-hot-toast'
import { CalendarX } from 'lucide-react'
import { requestBooking } from '../../api/bookings'
import { getAvailableSlots } from '../../api/slots'
import AsyncContent from '../../components/AsyncContent'
import Card from '../../components/Card'
import EmptyState from '../../components/EmptyState'
import PageHeader from '../../components/PageHeader'
import { buttonClass } from '../../components/buttonStyles'
import { useFetch } from '../../hooks/useFetch'
import { getErrorMessage } from '../../utils/errors'
import { formatPeriod } from '../../utils/format'
import BookingForm from './BookingForm'

const SLOTS_PATH = '/company/slots'

export default function BookSlotPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const request = useFetch(getAvailableSlots)

  const save = async (form) => {
    try {
      const booking = await requestBooking(id, form)
      toast.success('Booking request sent')
      navigate(`/company/booking-requests/${booking.id}`, { replace: true })
    } catch (error) {
      if (![404, 409].includes(error.response?.status)) throw error
      // Another company was faster, or the slot was blocked. The slots page loads what is left.
      toast.error(getErrorMessage(error))
      navigate(SLOTS_PATH, { replace: true })
    }
  }

  return (
    <AsyncContent request={request} label="Loading slot">
      {(slots) => {
        const slot = slots.find((available) => String(available.id) === id)

        if (!slot) {
          return (
            <Card>
              <EmptyState
                icon={CalendarX}
                title="This slot is no longer available"
                description="Another company may have requested it, or the placement office may have closed it."
                action={
                  <Link to={SLOTS_PATH} className={buttonClass()}>
                    See available slots
                  </Link>
                }
              />
            </Card>
          )
        }

        return (
          <>
            <PageHeader title="Request a placement drive" description={formatPeriod(slot)} />
            <Card className="max-w-3xl">
              <BookingForm slot={slot} onSave={save} cancelTo={SLOTS_PATH} />
            </Card>
          </>
        )
      }}
    </AsyncContent>
  )
}
