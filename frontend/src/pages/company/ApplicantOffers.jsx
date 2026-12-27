import { useCallback } from 'react'
import { Link } from 'react-router'
import { getApplicationOffers } from '../../api/offers'
import AsyncContent from '../../components/AsyncContent'
import OfferStatusBadge from '../../components/OfferStatusBadge'
import TextLink from '../../components/TextLink'
import { buttonClass } from '../../components/buttonStyles'
import { useFetch } from '../../hooks/useFetch'
import { formatDateTime, formatSalary } from '../../utils/format'
import { canReleaseOffer } from '../../utils/offers'

/** Every offer of a selected applicant, newest first. */
export default function ApplicantOffers({ applicant }) {
  const request = useFetch(useCallback(() => getApplicationOffers(applicant.id), [applicant.id]))

  return (
    <section className="rounded-lg border border-slate-200 bg-white shadow-xs">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-200 px-5 py-4">
        <h2 className="text-sm font-semibold text-slate-900">Offers</h2>
        {canReleaseOffer(applicant) && (
          <Link to={`/company/applications/${applicant.id}/offers/new`} className={buttonClass()}>
            Release offer
          </Link>
        )}
      </div>
      <AsyncContent request={request} label="Loading offers">
        {(offers) =>
          offers.length === 0 ? (
            <p className="p-5 text-sm text-slate-600">No offer yet. {applicant.studentName} is selected, but has nothing to accept.</p>
          ) : (
            <ul className="divide-y divide-slate-200">
              {offers.map((offer) => (
                <li key={offer.id} className="flex flex-wrap items-start justify-between gap-3 p-5 text-sm">
                  <div className="min-w-0">
                    <TextLink to={`/company/offers/${offer.id}`}>{offer.jobTitle}</TextLink>
                    <p className="mt-0.5 text-slate-600">
                      {formatSalary(offer.annualCompensation)}, released {formatDateTime(offer.releasedAt)}
                    </p>
                  </div>
                  <OfferStatusBadge status={offer.status} />
                </li>
              ))}
            </ul>
          )
        }
      </AsyncContent>
    </section>
  )
}
