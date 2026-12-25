import { useCallback } from 'react'
import { useParams } from 'react-router'
import { cancelBooking, getMyBooking } from '../../api/bookings'
import AsyncContent from '../../components/AsyncContent'
import BookingDetails from '../../components/BookingDetails'
import ConfirmAction from '../../components/ConfirmAction'
import PageHeader from '../../components/PageHeader'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'

const NOTES = {
  PENDING: 'Waiting for the placement office. The slot is reserved for you until then.',
  APPROVED: 'Approved. You can now add draft jobs to the drive.',
  REJECTED: 'Rejected. You can request another slot.',
  CANCELLED: 'Cancelled.',
}

export default function CompanyBookingDetailsPage() {
  const { id } = useParams()
  const request = useFetch(useCallback(() => getMyBooking(id), [id]))

  return (
    <>
      <TextLink to="/company/booking-requests" className="mb-4 inline-block text-sm">
        Back to my booking requests
      </TextLink>
      <AsyncContent request={request} label="Loading booking request">
        {(booking) => (
          <>
            <PageHeader
              title={booking.driveTitle}
              description={NOTES[booking.status]}
              action={
                booking.status === 'PENDING' && (
                  <ConfirmAction
                    label="Cancel request"
                    variant="secondary"
                    title="Cancel this request?"
                    description="The slot becomes available to other companies. This cannot be undone."
                    confirmLabel="Yes, cancel request"
                    success="Request cancelled"
                    run={() => cancelBooking(booking.id)}
                    onDone={request.setData}
                    onFailed={request.reload}
                  />
                )
              }
            />
            <BookingDetails booking={booking} drivesPath="/company/drives" />
          </>
        )}
      </AsyncContent>
    </>
  )
}
