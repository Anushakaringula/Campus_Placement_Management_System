import { Handshake } from 'lucide-react'
import { getMyOffers } from '../../api/offers'
import AsyncContent from '../../components/AsyncContent'
import EmptyState from '../../components/EmptyState'
import OfferStatusBadge from '../../components/OfferStatusBadge'
import PageHeader from '../../components/PageHeader'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'
import { formatDateTime, formatSalary } from '../../utils/format'
import { EMPLOYMENT_TYPES } from '../../utils/offers'

function OfferSection({ title, offers, emptyTitle, emptyDescription }) {
  return (
    <section className="rounded-lg border border-slate-200 bg-white shadow-xs">
      <h2 className="border-b border-slate-200 px-5 py-4 text-sm font-semibold text-slate-900">{title}</h2>
      {offers.length === 0 ? (
        <EmptyState icon={Handshake} title={emptyTitle} description={emptyDescription} />
      ) : (
        <ul className="divide-y divide-slate-200">
          {offers.map((offer) => (
            <li key={offer.id} className="flex flex-wrap items-start justify-between gap-3 p-5 text-sm">
              <div className="min-w-0 space-y-1">
                <TextLink to={`/student/offers/${offer.id}`} className="font-medium break-words">
                  {offer.jobTitle}, {offer.companyName}
                </TextLink>
                <p className="text-slate-700">
                  {formatSalary(offer.annualCompensation)}, {EMPLOYMENT_TYPES[offer.employmentType].toLowerCase()},{' '}
                  {offer.workLocation}
                </p>
                <p className="text-slate-600">
                  {offer.status === 'RELEASED' ? 'Answer before' : 'Deadline was'} {formatDateTime(offer.acceptanceDeadline)}
                </p>
              </div>
              <OfferStatusBadge status={offer.status} />
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}

export default function OffersPage() {
  const request = useFetch(getMyOffers)

  return (
    <>
      <PageHeader title="My offers" description="Offers from companies that selected you. All times are Indian time." />
      <AsyncContent request={request} label="Loading offers">
        {(offers) => (
          <div className="max-w-4xl space-y-5">
            <OfferSection
              title="Waiting for your answer"
              // The most urgent one first. ISO dates sort as text.
              offers={offers
                .filter((offer) => offer.status === 'RELEASED')
                .sort((a, b) => a.acceptanceDeadline.localeCompare(b.acceptanceDeadline))}
              emptyTitle="No offers waiting for you"
              emptyDescription="When a company that selected you releases an offer, you can accept or decline it here."
            />
            <OfferSection
              title="Answered and closed offers"
              offers={offers.filter((offer) => offer.status !== 'RELEASED')}
              emptyTitle="No closed offers"
              emptyDescription="Accepted, declined, expired and revoked offers are kept here."
            />
          </div>
        )}
      </AsyncContent>
    </>
  )
}
