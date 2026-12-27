import { useCallback } from 'react'
import { useParams } from 'react-router'
import { getCompanyApplication } from '../../api/applications'
import { companyResumePath } from '../../api/resumes'
import ApplicantDetails from '../../components/ApplicantDetails'
import AsyncContent from '../../components/AsyncContent'
import PageHeader from '../../components/PageHeader'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'
import { companyActionsFor } from '../../utils/applications'
import ApplicantActions from './ApplicantActions'
import ApplicantInterviews from './ApplicantInterviews'
import ApplicantOffers from './ApplicantOffers'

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
            {applicant.status === 'SELECTED' && (
              <div className="mb-5">
                <ApplicantOffers applicant={applicant} />
              </div>
            )}
            <ApplicantDetails applicant={applicant} resumePath={companyResumePath(id)}>
              {companyActionsFor(applicant).length > 0 && (
                <div className="mt-5 border-t border-slate-200 pt-5">
                  <ApplicantActions applicant={applicant} onDone={request.setData} onFailed={request.reload} />
                  {applicant.status === 'SHORTLISTED' && !applicant.readyToSelect && (
                    <p className="mt-3 text-sm text-slate-600">
                      This applicant can be selected after passing every mandatory round.
                    </p>
                  )}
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
