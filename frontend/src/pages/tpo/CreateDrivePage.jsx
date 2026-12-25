import { Link, useNavigate } from 'react-router'
import toast from 'react-hot-toast'
import { Building2 } from 'lucide-react'
import { getAllCompanies } from '../../api/companies'
import { createDrive } from '../../api/drives'
import AsyncContent from '../../components/AsyncContent'
import Card from '../../components/Card'
import EmptyState from '../../components/EmptyState'
import PageHeader from '../../components/PageHeader'
import { buttonClass } from '../../components/buttonStyles'
import { useFetch } from '../../hooks/useFetch'
import DriveForm from './DriveForm'

export default function CreateDrivePage() {
  const navigate = useNavigate()
  const request = useFetch(getAllCompanies)

  const save = async (form) => {
    const drive = await createDrive(form)
    toast.success('Placement drive created')
    navigate(`/tpo/drives/${drive.id}`, { replace: true })
  }

  return (
    <>
      <PageHeader title="Create placement drive" description="For a visit agreed directly with a company. Students see the drive as soon as you create it." />
      <Card className="max-w-3xl">
        <AsyncContent request={request} label="Loading companies">
          {(companies) =>
            companies.length > 0 ? (
              <DriveForm companies={companies} onSave={save} cancelTo="/tpo/drives" />
            ) : (
              <EmptyState
                icon={Building2}
                title="No companies yet"
                description="A drive needs a registered company."
                action={
                  <Link to="/tpo/companies/new" className={buttonClass()}>
                    Create company
                  </Link>
                }
              />
            )
          }
        </AsyncContent>
      </Card>
    </>
  )
}
