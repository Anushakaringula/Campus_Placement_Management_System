import { formatDate, formatSalary } from '../utils/format'
import { eligibilityRules } from '../utils/jobs'
import Card from './Card'
import DetailList from './DetailList'
import DriveDetails from './DriveDetails'
import TextLink from './TextLink'

/** `drivesPath` is this role's list of drives, used to link to the job's drive. Leave it out for no link. */
export default function JobDetails({ job, drivesPath }) {
  return (
    <>
      <Card title="Job details">
        <DetailList
          items={[
            ['Location', job.location],
            ['Annual salary', formatSalary(job.salary)],
            ['Vacancies', job.vacancies],
            ['Application deadline', formatDate(job.applicationDeadline)],
          ]}
        />
      </Card>
      <Card title="Eligibility rules" description="The placement policy of the placement office applies as well.">
        <DetailList items={eligibilityRules(job)} />
      </Card>
      {job.drive && (
        <DriveDetails
          title="Placement drive"
          drive={job.drive}
          action={
            drivesPath && (
              <TextLink to={`${drivesPath}/${job.drive.id}`} className="text-sm">
                View drive
              </TextLink>
            )
          }
        />
      )}
      <Card title="Description">
        <p className="text-sm leading-relaxed break-words whitespace-pre-line text-slate-700">
          {job.description || 'Not provided'}
        </p>
      </Card>
    </>
  )
}
