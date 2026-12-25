import { useCallback } from 'react'
import { Navigate, useNavigate, useParams } from 'react-router'
import toast from 'react-hot-toast'
import { getDrive, updateDrive } from '../../api/drives'
import AsyncContent from '../../components/AsyncContent'
import Card from '../../components/Card'
import PageHeader from '../../components/PageHeader'
import { useFetch } from '../../hooks/useFetch'
import DriveForm from './DriveForm'

export default function EditDrivePage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const request = useFetch(useCallback(() => getDrive(id), [id]))
  const detailsPath = `/tpo/drives/${id}`

  const save = async (form) => {
    await updateDrive(id, form)
    toast.success('Placement drive updated')
    navigate(detailsPath, { replace: true })
  }

  return (
    <AsyncContent request={request} label="Loading placement drive">
      {({ drive }) =>
        drive.status === 'SCHEDULED' && drive.startAt ? (
          <>
            <PageHeader title="Edit placement drive" description="Only scheduled drives can be edited." />
            <Card className="max-w-3xl">
              <DriveForm drive={drive} onSave={save} cancelTo={detailsPath} />
            </Card>
          </>
        ) : (
          <Navigate to={detailsPath} replace />
        )
      }
    </AsyncContent>
  )
}
