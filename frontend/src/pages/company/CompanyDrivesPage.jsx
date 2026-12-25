import { getCompanyDrives } from '../../api/drives'
import DriveList from '../../components/DriveList'
import PageHeader from '../../components/PageHeader'
import { useFetch } from '../../hooks/useFetch'

export default function CompanyDrivesPage() {
  return (
    <>
      <PageHeader
        title="My placement drives"
        description="Confirmed drives. You can add draft jobs to them."
      />
      <DriveList
        request={useFetch(getCompanyDrives)}
        basePath="/company/drives"
        emptyDescription="Drives appear here when the placement office approves your booking request."
      />
    </>
  )
}
