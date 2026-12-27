import { useCallback } from 'react'
import { useLocation, useParams } from 'react-router'
import { getAuditLog } from '../../api/auditLogs'
import AsyncContent from '../../components/AsyncContent'
import Card from '../../components/Card'
import DataTable from '../../components/DataTable'
import DetailList from '../../components/DetailList'
import PageHeader from '../../components/PageHeader'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'
import { AUDIT_RESOURCES, auditActionLabel, auditChanges, auditResourceLabel } from '../../utils/audit'
import { formatDateTime } from '../../utils/format'
import { ROLE_LABELS } from '../../utils/roles'

// Long values wrap, although other tables keep each cell on one line.
const value = (text) => <span className="block max-w-md min-w-32 break-words whitespace-normal">{text}</span>

const FIELD = { heading: 'Field', render: (change) => change.label }
const BEFORE = { heading: 'Before', render: (change) => value(change.before) }
const AFTER = { heading: 'After', render: (change) => value(change.after) }
const CREATED = { heading: 'Value', render: (change) => value(change.after) }

export default function AuditLogDetailsPage() {
  const { id } = useParams()
  // The list sends its filters along. They are missing when this page is opened directly.
  const filters = useLocation().state?.filters ?? ''
  const request = useFetch(useCallback(() => getAuditLog(id), [id]))

  return (
    <>
      <TextLink to={`/tpo/audit-logs${filters}`} className="mb-4 inline-block text-sm">
        Back to audit log
      </TextLink>
      <AsyncContent request={request} label="Loading audit record">
        {(log) => {
          const path = AUDIT_RESOURCES[log.resourceType]?.path
          const history = `/tpo/audit-logs?resourceType=${log.resourceType}&resourceId=${log.resourceId}`
          const changes = auditChanges(log)
          return (
            <>
              <PageHeader title={auditActionLabel(log.action)} description={log.resourceLabel} />
              <div className="space-y-5">
                <Card
                  title="Details"
                  action={
                    <TextLink to={history} className="text-sm">
                      Full history of this record
                    </TextLink>
                  }
                >
                  <DetailList
                    items={[
                      ['Performed by', `${log.actorName} (${ROLE_LABELS[log.actorRole] ?? 'automatic'})`],
                      ['Date and time', formatDateTime(log.occurredAt)],
                      [
                        'Affected record',
                        path ? <TextLink to={`${path}/${log.resourceId}`}>{log.resourceLabel}</TextLink> : log.resourceLabel,
                      ],
                      ['Record type', `${auditResourceLabel(log.resourceType)}, number ${log.resourceId}`],
                    ]}
                  />
                </Card>
                <Card
                  title={log.previousState ? 'What changed' : 'Created with'}
                  description={
                    changes.some((change) => change.after === 'Hidden' || change.before === 'Hidden') &&
                    'Private values, such as links and feedback, are shown only as "Hidden".'
                  }
                >
                  <DataTable
                    label="Changed fields"
                    columns={log.previousState ? [FIELD, BEFORE, AFTER] : [FIELD, CREATED]}
                    rows={changes}
                  />
                </Card>
              </div>
            </>
          )
        }}
      </AsyncContent>
    </>
  )
}
