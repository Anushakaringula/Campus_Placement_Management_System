import { getMyInterviews } from '../../api/interviews'
import AsyncContent from '../../components/AsyncContent'
import InterviewList from '../../components/InterviewList'
import { useFetch } from '../../hooks/useFetch'

/** Interview rounds of one application. */
export default function ApplicationInterviews({ applicationId }) {
  const request = useFetch(getMyInterviews)

  return (
    <section className="rounded-lg border border-slate-200 bg-white shadow-xs">
      <h2 className="border-b border-slate-200 px-5 py-4 text-sm font-semibold text-slate-900">Interviews</h2>
      <AsyncContent request={request} label="Loading interviews">
        {(interviews) => {
          const mine = interviews.filter((interview) => interview.applicationId === applicationId)
          return mine.length > 0 ? (
            <InterviewList interviews={mine} />
          ) : (
            <p className="p-5 text-sm text-slate-600">No interviews have been scheduled for this application.</p>
          )
        }}
      </AsyncContent>
    </section>
  )
}
