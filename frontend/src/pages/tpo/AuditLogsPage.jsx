import { useCallback, useEffect, useState } from 'react'
import { History, SearchX } from 'lucide-react'
import { useSearchParams } from 'react-router'
import { searchAuditLogs } from '../../api/auditLogs'
import AsyncContent from '../../components/AsyncContent'
import Button from '../../components/Button'
import DataTable from '../../components/DataTable'
import DateRangeFilter from '../../components/DateRangeFilter'
import EmptyState from '../../components/EmptyState'
import ListToolbar from '../../components/ListToolbar'
import PageHeader from '../../components/PageHeader'
import Pagination from '../../components/Pagination'
import SelectFilter from '../../components/SelectFilter'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'
import { AUDIT_RESOURCES, auditActionLabel, auditActionOptions, auditResourceLabel, isActionOf } from '../../utils/audit'
import { formatDateTime } from '../../utils/format'
import { ROLE_LABELS } from '../../utils/roles'

const SEARCH_DELAY = 300
const FILTERS = ['search', 'resourceType', 'resourceId', 'action', 'role', 'from', 'to']
const RESOURCE_OPTIONS = Object.entries(AUDIT_RESOURCES).map(([key, { label }]) => [key, label])
const SORT_OPTIONS = [
  ['OLDEST', 'Oldest first'],
  ['ACTOR', 'By person'],
  ['ACTION', 'By action'],
]

/** The link carries the address of this list, for the "Back to audit log" link. */
const actionColumn = (filters) => ({
  heading: 'Action',
  render: (log) => (
    <TextLink to={`/tpo/audit-logs/${log.id}`} state={{ filters }}>
      {auditActionLabel(log.action)}
    </TextLink>
  ),
})

const COLUMNS = [
  {
    heading: 'Affected record',
    render: (log) => (
      <>
        <p className="max-w-xs truncate" title={log.resourceLabel}>
          {log.resourceLabel}
        </p>
        <p className="text-xs text-slate-500">{auditResourceLabel(log.resourceType)}</p>
      </>
    ),
  },
  {
    heading: 'Performed by',
    render: (log) => (
      <>
        {log.actorName}
        <p className="text-xs text-slate-500">{ROLE_LABELS[log.actorRole] ?? 'Automatic'}</p>
      </>
    ),
  },
  { heading: 'Date and time', render: (log) => formatDateTime(log.occurredAt) },
]

/**
 * The server searches, sorts and splits the log into pages, because it only ever grows.
 * All choices are in the address, so going back from a record returns to the same list.
 */
export default function AuditLogsPage() {
  const [params, setParams] = useSearchParams()
  const get = (name) => params.get(name) ?? ''
  const search = get('search')
  const [query, setQuery] = useState(search)
  const page = Math.max(0, Math.trunc(Number(get('page'))) || 0)
  const isFiltered = FILTERS.some((name) => get(name))

  const address = params.toString()
  const request = useFetch(
    useCallback(() => {
      const filters = Object.fromEntries(new URLSearchParams(address))
      return searchAuditLogs({ ...filters, page })
    }, [address, page]),
  )

  /** Every change except the page itself goes back to the first page. */
  const update = (changes) => {
    const next = { ...Object.fromEntries(params), page: '', ...changes }
    setParams(Object.fromEntries(Object.entries(next).filter(([, value]) => value)), { replace: true })
  }

  // Waits until typing stops, so a word is one request and not one per letter.
  useEffect(() => {
    if (query.trim() === search) return undefined
    const timer = setTimeout(() => update({ search: query.trim() }), SEARCH_DELAY)
    return () => clearTimeout(timer)
  })

  const clear = () => {
    setQuery('')
    setParams({}, { replace: true })
  }

  return (
    <>
      <PageHeader
        title="Audit log"
        description="Who did what, and when, in Indian time. Records cannot be changed or deleted."
        action={
          isFiltered && (
            <Button variant="secondary" onClick={clear}>
              Clear filters
            </Button>
          )
        }
      />
      <div className="rounded-lg border border-slate-200 bg-white shadow-xs">
        <ListToolbar
          label="Search the audit log"
          placeholder="Search person or affected record"
          query={query}
          onQueryChange={setQuery}
          shown={request.data?.items.length ?? 0}
          total={request.data?.totalItems ?? 0}
        >
          <SelectFilter
            label="Filter by record type"
            allLabel="All record types"
            options={RESOURCE_OPTIONS}
            value={get('resourceType')}
            onChange={(resourceType) =>
              update({
                resourceType,
                resourceId: '',
                action: isActionOf(get('action'), resourceType) ? get('action') : '',
              })
            }
          />
          <SelectFilter
            label="Filter by action"
            allLabel="All actions"
            options={auditActionOptions(get('resourceType'))}
            value={get('action')}
            onChange={(action) => update({ action })}
          />
          <SelectFilter
            label="Filter by role"
            allLabel="All roles"
            options={Object.entries(ROLE_LABELS)}
            value={get('role')}
            onChange={(role) => update({ role })}
          />
          <DateRangeFilter value={{ from: get('from'), to: get('to') }} onChange={update} />
          <SelectFilter
            label="Sort by"
            allLabel="Newest first"
            options={SORT_OPTIONS}
            value={get('sort')}
            onChange={(sort) => update({ sort })}
          />
        </ListToolbar>
        {get('resourceId') && (
          <p className="border-b border-slate-200 bg-slate-50 px-4 py-2 text-sm text-slate-600">
            Showing the history of one record: {auditResourceLabel(get('resourceType')).toLowerCase()} number{' '}
            {get('resourceId')}.
          </p>
        )}
        <AsyncContent request={request} label="Loading audit log">
          {({ items, totalPages }) => (
            <>
              {items.length > 0 ? (
                <DataTable label="Audit log table" columns={[actionColumn(address && `?${address}`), ...COLUMNS]} rows={items} />
              ) : isFiltered || page > 0 ? (
                <EmptyState icon={SearchX} title="No matching records" description="Try another search or filter." />
              ) : (
                <EmptyState
                  icon={History}
                  title="No records yet"
                  description="Actions appear here from now on. Earlier ones were not recorded."
                />
              )}
              <Pagination page={page} totalPages={totalPages} onChange={(next) => update({ page: String(next) })} />
            </>
          )}
        </AsyncContent>
      </div>
    </>
  )
}
