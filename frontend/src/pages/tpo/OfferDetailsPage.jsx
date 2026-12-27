import { useCallback } from 'react'
import { useLocation, useParams } from 'react-router'
import { getOffer } from '../../api/offers'
import AsyncContent from '../../components/AsyncContent'
import OfferDetails from '../../components/OfferDetails'
import PageHeader from '../../components/PageHeader'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'

export default function OfferDetailsPage() {
  const { id } = useParams()
  const { state } = useLocation()
  const request = useFetch(useCallback(() => getOffer(id), [id]))

  return (
    <>
      <TextLink to={`/tpo/offers${state?.filters ?? ''}`} className="mb-4 inline-block text-sm">
        Back to offers
      </TextLink>
      <AsyncContent request={request} label="Loading offer">
        {(offer) => (
          <>
            <PageHeader title={offer.studentName} description={`${offer.jobTitle}, ${offer.companyName}`} />
            <OfferDetails offer={offer}>
              <div className="mt-5 space-y-2 border-t border-slate-200 pt-5 text-sm">
                <TextLink to={`/tpo/applications/${offer.applicationId}`} className="block">
                  View application
                </TextLink>
                <TextLink to={`/tpo/audit-logs?resourceType=OFFER&resourceId=${offer.id}`} className="block">
                  View history
                </TextLink>
              </div>
            </OfferDetails>
          </>
        )}
      </AsyncContent>
    </>
  )
}
