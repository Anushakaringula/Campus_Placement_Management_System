import { useCallback } from 'react'
import { useParams } from 'react-router'
import { getCompanyOffer, revokeOffer } from '../../api/offers'
import AsyncContent from '../../components/AsyncContent'
import FormAction from '../../components/FormAction'
import OfferDetails from '../../components/OfferDetails'
import PageHeader from '../../components/PageHeader'
import TextField from '../../components/TextField'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'

export default function CompanyOfferDetailsPage() {
  const { id } = useParams()
  const request = useFetch(useCallback(() => getCompanyOffer(id), [id]))

  return (
    <>
      <TextLink to="/company/offers" className="mb-4 inline-block text-sm">
        Back to offers
      </TextLink>
      <AsyncContent request={request} label="Loading offer">
        {(offer) => (
          <>
            <PageHeader title={`Offer for ${offer.studentName}`} description={offer.jobTitle} />
            <OfferDetails offer={offer}>
              <div className="mt-5 space-y-4 border-t border-slate-200 pt-5">
                {offer.status === 'RELEASED' && (
                  <FormAction
                    label="Revoke offer"
                    variant="secondary"
                    title="Revoke this offer?"
                    description={`${offer.studentName} can no longer accept it. This cannot be undone, but you can release a new offer.`}
                    confirmLabel="Revoke this offer"
                    cancelLabel="Keep offer"
                    success="Offer revoked"
                    initialValues={{ reason: '' }}
                    validate={({ reason }) => (reason.trim() ? {} : { reason: 'Enter a reason' })}
                    run={(values) => revokeOffer(offer.id, values)}
                    onDone={request.setData}
                    onFailed={request.reload}
                  >
                    {(field) => (
                      <TextField label="Reason" multiline rows={3} maxLength={500} hint="The student will read it." {...field('reason')} />
                    )}
                  </FormAction>
                )}
                <TextLink to={`/company/applications/${offer.applicationId}`} className="block text-sm">
                  View applicant and all offers
                </TextLink>
              </div>
            </OfferDetails>
          </>
        )}
      </AsyncContent>
    </>
  )
}
