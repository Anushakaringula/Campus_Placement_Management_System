import { useCallback } from 'react'
import { useParams } from 'react-router'
import { getCompanyApplication } from '../../api/applications'
import ApplicantDetails from '../../components/ApplicantDetails'
import AsyncContent from '../../components/AsyncContent'
import PageHeader from '../../components/PageHeader'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'
import { companyActionsFor } from '../../utils/applications'
import ApplicantActions from './ApplicantActions'
import ApplicantInterviews from './ApplicantInterviews'

export default function ApplicantDetailsPage() {
  const { id } = useParams()
  const request = useFetch(useCallback(() => getCompanyApplication(id), [id]))

  return (
    <>
      <TextLink to="/company/applications" className="mb-4 inline-block text-sm">
        Back to all applicants
      </TextLink>
      <AsyncContent request={request} label="Loading applicant">
        {(applicant) => (
          <>
            <PageHeader title={applicant.studentName} description={applicant.jobTitle} />
            <ApplicantDetails applicant={applicant}>
              {companyActionsFor(applicant.status).length > 0 && (
                <div className="mt-5 border-t border-slate-200 pt-5">
                  <ApplicantActions applicant={applicant} onDone={request.setData} onFailed={request.reload} />
                </div>
              )}
            </ApplicantDetails>
            <div className="mt-5">
              {/* The key reloads the rounds after a status change, because a final status cancels them. */}
              <ApplicantInterviews key={applicant.status} applicant={applicant} onFailed={request.reload} />
            </div>
          </>
        )}
      </AsyncContent>
    </>
  )
}
