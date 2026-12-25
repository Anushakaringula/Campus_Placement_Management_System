import { useCallback } from 'react'
import { Link } from 'react-router'
import { CalendarClock } from 'lucide-react'
import { getApplicationInterviews } from '../../api/interviews'
import AsyncContent from '../../components/AsyncContent'
import EmptyState from '../../components/EmptyState'
import InterviewList from '../../components/InterviewList'
import { buttonClass } from '../../components/buttonStyles'
import { useFetch } from '../../hooks/useFetch'
import { replaceById } from '../../utils/applications'
import InterviewActions from './InterviewActions'

/** Every round of one applicant. onFailed reloads the applicant too, because its status may have changed. */
export default function ApplicantInterviews({ applicant, onFailed }) {
  const request = useFetch(useCallback(() => getApplicationInterviews(applicant.id), [applicant.id]))
  const shortlisted = applicant.status === 'SHORTLISTED'

  return (
    <section className="rounded-lg border border-slate-200 bg-white shadow-xs">
      <div className="flex flex-wrap items-center justify-between gap-4 border-b border-slate-200 px-5 py-4">
        <h2 className="text-sm font-semibold text-slate-900">Interviews</h2>
        {shortlisted && (
          <Link to={`/company/applications/${applicant.id}/interviews/new`} className={buttonClass()}>
            Schedule interview
          </Link>
        )}
      </div>
      <AsyncContent request={request} label="Loading interviews">
        {(interviews) =>
          interviews.length > 0 ? (
            <InterviewList
              interviews={interviews}
              renderActions={(interview) => (
                <InterviewActions
                  interview={interview}
                  onDone={(updated) => request.setData(replaceById(interviews, updated))}
                  onFailed={onFailed}
                />
              )}
            />
          ) : (
            <EmptyState
              icon={CalendarClock}
              title="No interviews"
              description={
                shortlisted
                  ? 'Schedule the first round. Interviews are optional.'
                  : 'Interviews can be scheduled while an applicant is shortlisted.'
              }
            />
          )
        }
      </AsyncContent>
    </section>
  )
}
