import { useCallback } from 'react'
import { Link, useParams } from 'react-router'
import { Pencil } from 'lucide-react'
import { cancelDrive, completeDrive, getDrive, startDrive } from '../../api/drives'
import AsyncContent from '../../components/AsyncContent'
import ConfirmAction from '../../components/ConfirmAction'
import DriveDetails from '../../components/DriveDetails'
import DriveJobs from '../../components/DriveJobs'
import PageHeader from '../../components/PageHeader'
import TextLink from '../../components/TextLink'
import { buttonClass } from '../../components/buttonStyles'
import { useFetch } from '../../hooks/useFetch'
import { hasEnded, needsSlot } from '../../utils/drives'
import { formatDrivePeriod } from '../../utils/format'

function DriveActions({ drive, onDone, onFailed }) {
  const shared = { onDone, onFailed }

  return (
    <div className="flex flex-wrap gap-3">
      {drive.status === 'SCHEDULED' && needsSlot(drive) && (
        <Link to={`/tpo/drives/${drive.id}/reschedule`} className={buttonClass()}>
          Assign slot
        </Link>
      )}
      {drive.status === 'SCHEDULED' && !needsSlot(drive) && (
        <>
          <Link to={`/tpo/drives/${drive.id}/edit`} className={buttonClass('secondary')}>
            <Pencil className="size-4" aria-hidden="true" />
            Edit
          </Link>
          <Link to={`/tpo/drives/${drive.id}/reschedule`} className={buttonClass('secondary')}>
            Reschedule
          </Link>
          <ConfirmAction
            label="Start drive"
            title="Start this drive?"
            description="You cannot edit or reschedule a drive after it starts. Students can still apply until the registration deadline."
            confirmLabel="Start now"
            success="Drive started"
            run={() => startDrive(drive.id)}
            {...shared}
          />
        </>
      )}
      {drive.status === 'ONGOING' && (
        <ConfirmAction
          label="Complete drive"
          title="Complete this drive?"
          description="Its jobs will take no new applications. The company can still process existing applicants. This cannot be undone."
          confirmLabel="Complete now"
          success="Drive completed"
          run={() => completeDrive(drive.id)}
          {...shared}
        />
      )}
      {!hasEnded(drive) && (
        <ConfirmAction
          label="Cancel drive"
          variant="secondary"
          title="Cancel this drive?"
          description="Students will no longer see it, and its jobs will take no new applications. Existing applications are kept. Its slot becomes available again. This cannot be undone."
          confirmLabel="Yes, cancel drive"
          success="Drive cancelled"
          run={() => cancelDrive(drive.id)}
          {...shared}
        />
      )}
    </div>
  )
}

export default function DriveDetailsPage() {
  const { id } = useParams()
  const request = useFetch(useCallback(() => getDrive(id), [id]))

  return (
    <>
      <TextLink to="/tpo/drives" className="mb-4 inline-block text-sm">
        Back to placement drives
      </TextLink>
      <AsyncContent request={request} label="Loading placement drive">
        {({ drive, jobs }) => (
          <>
            <PageHeader
              title={`${drive.companyName} placement drive`}
              description={formatDrivePeriod(drive)}
              action={
                <DriveActions
                  drive={drive}
                  onDone={(updated) => request.setData({ drive: updated, jobs })}
                  onFailed={request.reload}
                />
              }
            />
            {needsSlot(drive) && (
              <p className="mb-5 max-w-4xl rounded-md border border-amber-200 bg-amber-50 px-3 py-2.5 text-sm text-amber-800">
                This drive has a date but no time, because it was created before the drive calendar.
                {drive.status === 'SCHEDULED' && ' Assign a slot before you edit or start it.'} Until this is settled, its
                whole date cannot be booked.
              </p>
            )}
            <div className="max-w-4xl space-y-5">
              <DriveDetails drive={drive} />
              <DriveJobs jobs={jobs} emptyDescription="The company adds jobs when it creates or edits a draft." />
            </div>
          </>
        )}
      </AsyncContent>
    </>
  )
}
