import { useState } from 'react'
import toast from 'react-hot-toast'
import { Pencil } from 'lucide-react'
import { getMyCompany, updateMyCompany } from '../../api/companies'
import AsyncContent from '../../components/AsyncContent'
import Button from '../../components/Button'
import Card from '../../components/Card'
import CompanyDetails from '../../components/CompanyDetails'
import CompanyFields from '../../components/CompanyFields'
import FormAlert from '../../components/FormAlert'
import PageHeader from '../../components/PageHeader'
import { useFetch } from '../../hooks/useFetch'
import { useForm } from '../../hooks/useForm'
import { validateCompany } from '../../utils/validation'
import CompanyProfileMissing from './CompanyProfileMissing'

function CompanyForm({ company, onSaved, onCancel }) {
  const { field, formError, submitting, handleSubmit } = useForm({
    initialValues: {
      companyName: company.companyName,
      website: company.website ?? '',
      industry: company.industry ?? '',
      location: company.location ?? '',
      contactPerson: company.contactPerson ?? '',
      contactEmail: company.contactEmail ?? '',
    },
    validate: validateCompany,
    onSubmit: async (values) => {
      onSaved(await updateMyCompany(values))
      toast.success('Company profile updated')
    },
  })

  return (
    <form onSubmit={handleSubmit} noValidate className="space-y-5">
      <FormAlert message={formError} />
      <CompanyFields field={field} />
      <div className="flex justify-end gap-3 border-t border-slate-200 pt-5">
        <Button variant="secondary" onClick={onCancel} disabled={submitting}>
          Cancel
        </Button>
        <Button type="submit" loading={submitting}>
          Save changes
        </Button>
      </div>
    </form>
  )
}

export default function CompanyProfilePage() {
  const request = useFetch(getMyCompany)
  const [editing, setEditing] = useState(false)

  if (request.error?.response?.status === 404) return <CompanyProfileMissing />

  return (
    <AsyncContent request={request} label="Loading company profile">
      {(company) => (
        <>
          <PageHeader
            title="Company profile"
            description="Students see your company name on every job you publish."
            action={
              !editing && (
                <Button onClick={() => setEditing(true)}>
                  <Pencil className="size-4" aria-hidden="true" />
                  Edit profile
                </Button>
              )
            }
          />
          <Card title="Company details" className="max-w-3xl">
            {editing ? (
              <CompanyForm
                company={company}
                onSaved={(saved) => {
                  request.setData(saved)
                  setEditing(false)
                }}
                onCancel={() => setEditing(false)}
              />
            ) : (
              <CompanyDetails company={company} />
            )}
          </Card>
        </>
      )}
    </AsyncContent>
  )
}
