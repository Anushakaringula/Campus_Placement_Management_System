import { useState } from 'react'
import { Link } from 'react-router'
import { Building2, Plus, SearchX } from 'lucide-react'
import { getAllCompanies } from '../../api/companies'
import AsyncContent from '../../components/AsyncContent'
import DataTable from '../../components/DataTable'
import EmptyState from '../../components/EmptyState'
import ListToolbar from '../../components/ListToolbar'
import PageHeader from '../../components/PageHeader'
import TextLink from '../../components/TextLink'
import { buttonClass } from '../../components/buttonStyles'
import { useFetch } from '../../hooks/useFetch'
import { matchesSearch } from '../../utils/jobs'

const SEARCH_KEYS = ['companyName', 'industry', 'location', 'contactPerson', 'contactEmail', 'loginEmail']
const COLUMNS = [
  { heading: 'Company', render: (c) => <TextLink to={`/tpo/companies/${c.id}`}>{c.companyName}</TextLink> },
  { heading: 'Industry', render: (c) => c.industry },
  { heading: 'Location', render: (c) => c.location },
  { heading: 'Contact person', render: (c) => c.contactPerson },
  { heading: 'Contact email', render: (c) => c.contactEmail },
]

export default function CompaniesPage() {
  const request = useFetch(getAllCompanies)
  const [query, setQuery] = useState('')

  return (
    <>
      <PageHeader
        title="Manage companies"
        description="Companies that can post jobs on this portal."
        action={
          <Link to="/tpo/companies/new" className={buttonClass()}>
            <Plus className="size-4" aria-hidden="true" />
            Create company
          </Link>
        }
      />
      <AsyncContent request={request} label="Loading companies">
        {(companies) => {
          const matches = companies.filter((company) => matchesSearch(company, SEARCH_KEYS, query))
          return (
            <div className="rounded-lg border border-slate-200 bg-white shadow-xs">
              {companies.length === 0 ? (
                <EmptyState
                  icon={Building2}
                  title="No companies yet"
                  description="Create a company account so its representative can log in and post jobs."
                />
              ) : (
                <>
                  <ListToolbar
                    label="Search companies"
                    placeholder="Search name, industry or contact"
                    query={query}
                    onQueryChange={setQuery}
                    shown={matches.length}
                    total={companies.length}
                  />
                  {matches.length > 0 ? (
                    <DataTable label="Companies table" columns={COLUMNS} rows={matches} />
                  ) : (
                    <EmptyState icon={SearchX} title="No matching companies" description="Try a different search." />
                  )}
                </>
              )}
            </div>
          )
        }}
      </AsyncContent>
    </>
  )
}
