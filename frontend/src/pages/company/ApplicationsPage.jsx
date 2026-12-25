import { getCompanyApplications } from '../../api/applications'
import PageHeader from '../../components/PageHeader'
import { useFetch } from '../../hooks/useFetch'
import ApplicantsList from './ApplicantsList'

export default function ApplicationsPage() {
  const request = useFetch(getCompanyApplications)

  return (
    <>
      <PageHeader title="All applicants" description="Everyone who has applied for your jobs." />
      <ApplicantsList request={request} showJob />
    </>
  )
}
