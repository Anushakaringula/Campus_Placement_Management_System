import { Link } from 'react-router'
import { Plus } from 'lucide-react'
import { getAllDrives } from '../../api/drives'
import DriveList from '../../components/DriveList'
import PageHeader from '../../components/PageHeader'
import { buttonClass } from '../../components/buttonStyles'
import { useFetch } from '../../hooks/useFetch'

export default function DrivesPage() {
  return (
    <>
      <PageHeader
        title="Placement drives"
        description="Confirmed company visits. Companies add their jobs to a drive."
        action={
          <Link to="/tpo/drives/new" className={buttonClass()}>
            <Plus className="size-4" aria-hidden="true" />
            Create drive
          </Link>
        }
      />
      <DriveList
        request={useFetch(getAllDrives)}
        basePath="/tpo/drives"
        emptyDescription="Approve a booking request, or create a drive for a registered company."
      />
    </>
  )
}
