import { useCallback } from 'react'
import { useParams } from 'react-router'
import { approveBooking, getBooking, rejectBooking } from '../../api/bookings'
import AsyncContent from '../../components/AsyncContent'
import BookingDetails from '../../components/BookingDetails'
import FormAction from '../../components/FormAction'
import PageHeader from '../../components/PageHeader'
import TextField from '../../components/TextField'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'
import { validateBookingApproval, validateBookingRejection } from '../../utils/validation'

function ReviewActions({ booking, onDone, onFailed }) {
  if (booking.status !== 'PENDING') return null

  return (
    <div className="flex flex-wrap gap-3">
      {!booking.slotStarted && (
        <FormAction
          label="Approve"
          title="Approve this request?"
          description="This books the slot and schedules the drive. Students see the drive immediately."
          confirmLabel="Approve request"
          success="Request approved and drive scheduled"
          initialValues={{ registrationDeadline: booking.registrationDeadline, venue: '' }}
          validate={(values) => validateBookingApproval(values, booking)}
          run={(values) => approveBooking(booking.id, values)}
          onDone={onDone}
          onFailed={onFailed}
        >
          {(field) => (
            <>
              <TextField
                label="Registration deadline"
                type="date"
                hint="Students can apply until the end of this day"
                {...field('registrationDeadline')}
              />
              {booking.mode !== 'ONLINE' && <TextField label="Venue" {...field('venue')} />}
            </>
          )}
        </FormAction>
      )}
      <FormAction
        label="Reject"
        variant="secondary"
        title="Reject this request?"
        description="The slot becomes available to other companies. This cannot be undone."
        confirmLabel="Reject request"
        success="Request rejected"
        initialValues={{ reason: '' }}
        validate={validateBookingRejection}
        run={(values) => rejectBooking(booking.id, values)}
        onDone={onDone}
        onFailed={onFailed}
      >
        {(field) => (
          <TextField label="Reason" multiline rows={4} hint="The company sees this message" {...field('reason')} />
        )}
      </FormAction>
    </div>
  )
}

export default function BookingRequestDetailsPage() {
  const { id } = useParams()
  const request = useFetch(useCallback(() => getBooking(id), [id]))

  return (
    <>
      <TextLink to="/tpo/booking-requests" className="mb-4 inline-block text-sm">
        Back to booking requests
      </TextLink>
      <AsyncContent request={request} label="Loading booking request">
        {(booking) => (
          <>
            <PageHeader
              title={booking.driveTitle}
              description={
                booking.status === 'PENDING' && booking.slotStarted
                  ? 'The time of this slot has passed, so the request can only be rejected.'
                  : `Requested by ${booking.companyName}`
              }
              action={<ReviewActions booking={booking} onDone={request.setData} onFailed={request.reload} />}
            />
            <BookingDetails booking={booking} drivesPath="/tpo/drives" />
          </>
        )}
      </AsyncContent>
    </>
  )
}
