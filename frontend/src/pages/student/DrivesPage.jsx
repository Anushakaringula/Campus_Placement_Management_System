import { getOpenDrives } from '../../api/drives'
import DriveList from '../../components/DriveList'
import PageHeader from '../../components/PageHeader'
import { useFetch } from '../../hooks/useFetch'

export default function DrivesPage() {
  return (
    <>
      <PageHeader title="Placement drives" description="Scheduled and ongoing drives, with the nearest date first." />
      <DriveList
        request={useFetch(getOpenDrives)}
        basePath="/student/drives"
        statuses={['SCHEDULED', 'ONGOING']}
        emptyDescription="Drives appear here when the placement office schedules them."
      />
    </>
  )
}
