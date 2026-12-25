import { useCallback } from 'react'
import { Link, useParams } from 'react-router'
import { Pencil } from 'lucide-react'
import { blockSlot, getSlot, unblockSlot } from '../../api/slots'
import AsyncContent from '../../components/AsyncContent'
import Card from '../../components/Card'
import ConfirmAction from '../../components/ConfirmAction'
import DetailList from '../../components/DetailList'
import FormAction from '../../components/FormAction'
import PageHeader from '../../components/PageHeader'
import SlotStatusBadge from '../../components/SlotStatusBadge'
import TextField from '../../components/TextField'
import TextLink from '../../components/TextLink'
import { buttonClass } from '../../components/buttonStyles'
import { useFetch } from '../../hooks/useFetch'
import { formatDateTime, formatPeriod, formatTimeRange, formatTimestampDate } from '../../utils/format'
import { validateBlock } from '../../utils/validation'

function SlotActions({ slot, onDone, onFailed }) {
  if (slot.bookingRequestId) {
    return (
      <Link to={`/tpo/booking-requests/${slot.bookingRequestId}`} className={buttonClass()}>
        Review request
      </Link>
    )
  }
  if (slot.driveId) {
    return (
      <Link to={`/tpo/drives/${slot.driveId}`} className={buttonClass()}>
        View drive
      </Link>
    )
  }

  return (
    <div className="flex flex-wrap gap-3">
      {slot.status === 'AVAILABLE' && (
        <>
          <Link to={`/tpo/slots/${slot.id}/edit`} className={buttonClass('secondary')}>
            <Pencil className="size-4" aria-hidden="true" />
            Edit
          </Link>
          <FormAction
            label="Block slot"
            variant="secondary"
            title="Block this slot?"
            description="Companies cannot request it until you unblock it."
            confirmLabel="Block now"
            success="Slot blocked"
            initialValues={{ reason: '' }}
            validate={validateBlock}
            run={(values) => blockSlot(slot.id, values)}
            onDone={onDone}
            onFailed={onFailed}
          >
            {(field) => <TextField label="Reason" hint="Such as mid-semester exams or a holiday" {...field('reason')} />}
          </FormAction>
        </>
      )}
      {slot.status === 'BLOCKED' && !slot.started && (
        <ConfirmAction
          label="Unblock slot"
          title="Unblock this slot?"
          description="Companies can request it again."
          confirmLabel="Unblock now"
          success="Slot unblocked"
          run={() => unblockSlot(slot.id)}
          onDone={onDone}
          onFailed={onFailed}
        />
      )}
    </div>
  )
}

export default function SlotDetailsPage() {
  const { id } = useParams()
  const request = useFetch(useCallback(() => getSlot(id), [id]))

  return (
    <>
      <TextLink to="/tpo/slots" className="mb-4 inline-block text-sm">
        Back to drive calendar
      </TextLink>
      <AsyncContent request={request} label="Loading slot">
        {(slot) => (
          <>
            <PageHeader
              title="Drive slot"
              description={formatPeriod(slot)}
              action={<SlotActions slot={slot} onDone={request.setData} onFailed={request.reload} />}
            />
            <Card title="Slot details" className="max-w-4xl">
              <DetailList
                items={[
                  ['Status', <SlotStatusBadge key="status" slot={slot} />],
                  ['Company', slot.companyName ?? 'None'],
                  ['Date', formatTimestampDate(slot.startAt)],
                  ['Time', `${formatTimeRange(slot)} IST`],
                  ...(slot.blockReason ? [['Reason for blocking', slot.blockReason]] : []),
                  ['Notes', slot.notes],
                  ['Last changed', formatDateTime(slot.updatedAt)],
                ]}
              />
            </Card>
          </>
        )}
      </AsyncContent>
    </>
  )
}
