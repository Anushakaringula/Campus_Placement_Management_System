import { getAllBookings } from '../../api/bookings'
import BookingList from '../../components/BookingList'
import PageHeader from '../../components/PageHeader'
import { useFetch } from '../../hooks/useFetch'

export default function BookingRequestsPage() {
  return (
    <>
      <PageHeader title="Booking requests" description="Approve a request to schedule its placement drive." />
      <BookingList
        request={useFetch(getAllBookings)}
        basePath="/tpo/booking-requests"
        showCompany
        emptyDescription="Requests appear here when a company asks for an available slot."
      />
    </>
  )
}
