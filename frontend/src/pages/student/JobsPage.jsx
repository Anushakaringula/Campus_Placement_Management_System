import { useState } from 'react'
import { BriefcaseBusiness, SearchX } from 'lucide-react'
import { getOpenJobs } from '../../api/jobs'
import AsyncContent from '../../components/AsyncContent'
import EmptyState from '../../components/EmptyState'
import ListToolbar from '../../components/ListToolbar'
import PageHeader from '../../components/PageHeader'
import { useFetch } from '../../hooks/useFetch'
import { sharedRestriction } from '../../utils/eligibility'
import { matchesSearch } from '../../utils/jobs'
import EligibilityReasons from './EligibilityReasons'
import JobCard from './JobCard'

export default function JobsPage() {
  const request = useFetch(getOpenJobs)
  const [query, setQuery] = useState('')
  const [eligibleOnly, setEligibleOnly] = useState(false)

  return (
    <>
      <PageHeader title="Available jobs" description="Open roles, with those closing soonest first." />
      <AsyncContent request={request} label="Loading jobs">
        {(jobs) => {
          const restriction = sharedRestriction(jobs)
          const matches = jobs.filter(
            (job) => matchesSearch(job, ['title', 'companyName'], query) && (!eligibleOnly || job.eligibility.eligible),
          )
          return (
            <>
              {restriction && (
                <section aria-label="Why you cannot apply" className="mb-5 rounded-lg border border-navy-200 bg-navy-50 p-5">
                  <h2 className="mb-2 text-sm font-semibold text-slate-900">You cannot apply for more jobs</h2>
                  <EligibilityReasons eligibility={restriction} />
                </section>
              )}
              <div className="rounded-lg border border-slate-200 bg-white shadow-xs">
                {jobs.length === 0 ? (
                  <EmptyState
                    icon={BriefcaseBusiness}
                    title="No open jobs right now"
                    description="Jobs appear here when companies publish them."
                  />
                ) : (
                  <>
                    <ListToolbar
                      label="Search jobs"
                      placeholder="Search job title or company"
                      query={query}
                      onQueryChange={setQuery}
                      shown={matches.length}
                      total={jobs.length}
                    >
                      <label className="flex items-center gap-2 text-sm text-slate-700">
                        <input
                          type="checkbox"
                          checked={eligibleOnly}
                          onChange={(event) => setEligibleOnly(event.target.checked)}
                          className="size-4 accent-navy-800"
                        />
                        Eligible jobs only
                      </label>
                    </ListToolbar>
                    {matches.length > 0 ? (
                      <ul className="divide-y divide-slate-200">
                        {matches.map((job) => (
                          <JobCard key={job.id} job={job} hideReasons={restriction !== null} />
                        ))}
                      </ul>
                    ) : (
                      <EmptyState icon={SearchX} title="No matching jobs" description="Try another search or clear the filter." />
                    )}
                  </>
                )}
              </div>
            </>
          )
        }}
      </AsyncContent>
    </>
  )
}
