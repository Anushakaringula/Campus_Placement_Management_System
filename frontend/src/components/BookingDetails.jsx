import { DRIVE_MODES } from '../utils/drives'
import { formatDate, formatDateTime, formatPeriod } from '../utils/format'
import BookingStatusBadge from './BookingStatusBadge'
import Card from './Card'
import DetailList from './DetailList'
import DriveDetails from './DriveDetails'
import TextLink from './TextLink'

const longText = (text) => text && <span className="whitespace-pre-line">{text}</span>

/** A booking request and, once approved, its drive. `drivesPath` is where this role opens drives. */
export default function BookingDetails({ booking, drivesPath }) {
  const { drive } = booking

  return (
    <div className="max-w-4xl space-y-5">
      {booking.status === 'REJECTED' && (
        <Card title="Reason for rejection">
          <p className="text-sm break-words whitespace-pre-line text-slate-900">{booking.rejectionReason}</p>
        </Card>
      )}
      {drive && (
        <DriveDetails
          title={booking.status === 'APPROVED' ? 'Confirmed drive' : 'Cancelled drive'}
          drive={drive}
          action={
            <TextLink to={`${drivesPath}/${drive.id}`} className="shrink-0 text-sm">
              View drive
            </TextLink>
          }
        />
      )}
      <Card title="Request">
        <DetailList
          items={[
            ['Company', booking.companyName],
            ['Status', <BookingStatusBadge key="status" status={booking.status} />],
            ['Requested slot', formatPeriod({ startAt: booking.requestedStartAt, endAt: booking.requestedEndAt })],
            ['Mode', DRIVE_MODES[booking.mode]],
            ['Expected participants', booking.expectedParticipants.toLocaleString('en-IN')],
            ['Requested registration deadline', formatDate(booking.registrationDeadline)],
            ['Requested on', formatDateTime(booking.requestedAt)],
            ['Reviewed on', booking.reviewedAt ? formatDateTime(booking.reviewedAt) : 'Not reviewed'],
          ]}
        />
        <div className="mt-5 border-t border-slate-200 pt-5">
          <DetailList
            stacked
            items={[
              ['Recruitment rounds', longText(booking.recruitmentRounds)],
              ['Infrastructure requirements', longText(booking.infrastructureRequirements)],
              ['Additional notes', longText(booking.additionalNotes)],
            ]}
          />
        </div>
      </Card>
    </div>
  )
}
