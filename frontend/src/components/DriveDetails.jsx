import { DRIVE_MODES, driveNotice } from '../utils/drives'
import { formatDate, formatTimeRange } from '../utils/format'
import Card from './Card'
import DetailList from './DetailList'
import DriveStatusBadge from './DriveStatusBadge'

/** Drive facts for every role. `action` sits next to the title, for example a link to the drive. */
export default function DriveDetails({ drive, title = 'Drive details', action }) {
  const notice = driveNotice(drive)

  return (
    <Card title={title} action={action}>
      {notice && <p className="mb-5 text-sm text-slate-700">{notice}</p>}
      <DetailList
        items={[
          ['Company', drive.companyName],
          ['Status', <DriveStatusBadge key="status" status={drive.status} />],
          ...(drive.title ? [['Title', drive.title]] : []),
          ['Drive date', formatDate(drive.driveDate)],
          ['Time', drive.startAt ? `${formatTimeRange(drive)} IST` : 'Not decided yet'],
          ['Registration deadline', formatDate(drive.registrationDeadline)],
          ['Mode', DRIVE_MODES[drive.mode]],
          ['Venue', drive.mode === 'ONLINE' ? 'Not needed' : drive.venue],
        ]}
      />
    </Card>
  )
}
