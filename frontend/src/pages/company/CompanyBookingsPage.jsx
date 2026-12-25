import { Link } from 'react-router'
import { getMyBookings } from '../../api/bookings'
import BookingList from '../../components/BookingList'
import PageHeader from '../../components/PageHeader'
import { buttonClass } from '../../components/buttonStyles'
import { useFetch } from '../../hooks/useFetch'

export default function CompanyBookingsPage() {
  return (
    <>
      <PageHeader
        title="My booking requests"
        description="The placement office approves or rejects each request."
        action={
          <Link to="/company/slots" className={buttonClass()}>
            See available slots
          </Link>
        }
      />
      <BookingList
        request={useFetch(getMyBookings)}
        basePath="/company/booking-requests"
        emptyDescription="Choose an available slot to request a placement drive."
      />
    </>
  )
}
