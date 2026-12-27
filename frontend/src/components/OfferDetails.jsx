import { formatDate, formatDateTime, formatSalary } from '../utils/format'
import { closedLabel, EMPLOYMENT_TYPES } from '../utils/offers'
import Card from './Card'
import DetailList from './DetailList'
import OfferStatusBadge from './OfferStatusBadge'

/** One offer, for all three roles. Children, such as the buttons, appear in the status card. */
export default function OfferDetails({ offer, showStudent = true, children }) {
  return (
    <div className="grid items-start gap-5 lg:grid-cols-3">
      <Card title="Status" action={<OfferStatusBadge status={offer.status} />} className="lg:order-last">
        <DetailList
          stacked
          items={[
            ['Released on', formatDateTime(offer.releasedAt)],
            [offer.status === 'RELEASED' ? 'Answer before' : 'Acceptance deadline', formatDateTime(offer.acceptanceDeadline)],
            // An offer expires exactly at its deadline, so the line above already says when.
            ...(offer.closedAt && offer.status !== 'EXPIRED'
              ? [[closedLabel[offer.status], formatDateTime(offer.closedAt)]]
              : []),
            ...(offer.reason ? [['Reason', offer.reason]] : []),
          ]}
        />
        {children}
      </Card>
      <div className="space-y-5 lg:col-span-2">
        <Card title="Terms">
          <DetailList
            items={[
              ['Job title', offer.jobTitle],
              ['Company', offer.companyName],
              ['Annual compensation', formatSalary(offer.annualCompensation)],
              ['Employment type', EMPLOYMENT_TYPES[offer.employmentType]],
              ['Work location', offer.workLocation],
              ['Joining date', formatDate(offer.joiningDate)],
            ]}
          />
          {offer.additionalInstructions && (
            <div className="mt-5">
              <h3 className="text-xs font-medium text-slate-500">Additional instructions</h3>
              <p className="mt-1 text-sm break-words whitespace-pre-line text-slate-900">{offer.additionalInstructions}</p>
            </div>
          )}
        </Card>
        {showStudent && (
          <Card title="Student">
            <DetailList
              items={[
                ['Name', offer.studentName],
                ['Roll number', offer.rollNumber],
                ['Branch', offer.branch],
              ]}
            />
          </Card>
        )}
      </div>
    </div>
  )
}
