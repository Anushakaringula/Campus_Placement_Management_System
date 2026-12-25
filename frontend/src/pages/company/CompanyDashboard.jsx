import { Link } from 'react-router'
import { Plus } from 'lucide-react'
import { getMyCompany } from '../../api/companies'
import { getCompanyDashboard } from '../../api/dashboards'
import AsyncContent from '../../components/AsyncContent'
import Card from '../../components/Card'
import DetailList from '../../components/DetailList'
import PageHeader from '../../components/PageHeader'
import StatList from '../../components/StatList'
import TextLink from '../../components/TextLink'
import { buttonClass } from '../../components/buttonStyles'
import { useAuth } from '../../hooks/useAuth'
import { useFetch } from '../../hooks/useFetch'
import { applicationStats } from '../../utils/applications'
import { driveStats } from '../../utils/drives'
import { interviewStats } from '../../utils/interviews'
import CompanyProfileMissing from './CompanyProfileMissing'

export default function CompanyDashboard() {
  const { user } = useAuth()
  const company = useFetch(getMyCompany)
  const dashboard = useFetch(getCompanyDashboard)

  if (company.error?.response?.status === 404) return <CompanyProfileMissing />

  return (
    <>
      <PageHeader
        title={`Welcome, ${user.name}`}
        description="Manage your company profile, jobs and applicants."
        action={
          <Link to="/company/jobs/new" className={buttonClass()}>
            <Plus className="size-4" aria-hidden="true" />
            Create job
          </Link>
        }
      />
      <div className="grid items-start gap-5 lg:grid-cols-3">
        <Card title="Company" action={<TextLink to="/company/profile" className="text-sm">View profile</TextLink>}>
          <AsyncContent request={company} label="Loading company">
            {(data) => (
              <DetailList
                stacked
                items={[
                  ['Company name', data.companyName],
                  ['Industry', data.industry],
                  ['Location', data.location],
                ]}
              />
            )}
          </AsyncContent>
        </Card>
        <div className="space-y-5 lg:col-span-2">
          <Card title="Your jobs" action={<TextLink to="/company/jobs" className="text-sm">Manage jobs</TextLink>}>
            <AsyncContent request={dashboard} label="Loading jobs">
              {({ jobs }) => (
                <StatList
                  items={[
                    ['Total', jobs.total],
                    ['Draft', jobs.draft],
                    ['Published', jobs.open],
                    ['Expired', jobs.expired],
                    ['Closed', jobs.closed],
                  ]}
                />
              )}
            </AsyncContent>
          </Card>
          <Card
            title="Applications"
            action={<TextLink to="/company/applications" className="text-sm">View applicants</TextLink>}
          >
            <AsyncContent request={dashboard} label="Loading applications">
              {({ applications }) => <StatList items={applicationStats(applications)} />}
            </AsyncContent>
          </Card>
          <Card title="Interviews" action={<TextLink to="/company/interviews" className="text-sm">View interviews</TextLink>}>
            <AsyncContent request={dashboard} label="Loading interviews">
              {({ interviews }) => <StatList items={interviewStats(interviews)} />}
            </AsyncContent>
          </Card>
          <Card
            title="Placement drives"
            action={<TextLink to="/company/drives" className="text-sm">View drives</TextLink>}
          >
            <AsyncContent request={dashboard} label="Loading placement drives">
              {({ drives }) => <StatList items={driveStats(drives)} />}
            </AsyncContent>
          </Card>
          <Card title="Booking requests" action={<TextLink to="/company/slots" className="text-sm">Book a drive slot</TextLink>}>
            <AsyncContent request={dashboard} label="Loading booking requests">
              {({ pendingBookings }) => <StatList items={[['Waiting for review', pendingBookings]]} />}
            </AsyncContent>
          </Card>
        </div>
      </div>
    </>
  )
}
