import { useCallback } from 'react'
import { useParams } from 'react-router'
import { getCompany } from '../../api/companies'
import AsyncContent from '../../components/AsyncContent'
import Card from '../../components/Card'
import CompanyDetails from '../../components/CompanyDetails'
import PageHeader from '../../components/PageHeader'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'

export default function CompanyDetailsPage() {
  const { id } = useParams()
  const request = useFetch(useCallback(() => getCompany(id), [id]))

  return (
    <>
      <TextLink to="/tpo/companies" className="mb-4 inline-block text-sm">
        Back to companies
      </TextLink>
      <AsyncContent request={request} label="Loading company">
        {(company) => (
          <>
            <PageHeader title={company.companyName} />
            <Card title="Company details" className="max-w-3xl">
              <CompanyDetails company={company} />
            </Card>
          </>
        )}
      </AsyncContent>
    </>
  )
}
