import { useCallback } from 'react'
import { useParams } from 'react-router'
import { acceptOffer, declineOffer, getMyOffer } from '../../api/offers'
import { getMyPolicy } from '../../api/policy'
import AsyncContent from '../../components/AsyncContent'
import ConfirmAction from '../../components/ConfirmAction'
import FormAction from '../../components/FormAction'
import OfferDetails from '../../components/OfferDetails'
import PageHeader from '../../components/PageHeader'
import TextField from '../../components/TextField'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'
import { formatDate, formatSalary } from '../../utils/format'

/** `mine` is the placement policy with this student's own situation. */
function Decision({ offer, mine, request }) {
  // Accepting changes the student's situation, so both are loaded again.
  const actions = { onDone: request.reload, onFailed: request.reload }
  const { placementStartsAt, placedStudents } = mine.policy
  const becomesPlaced = placementStartsAt === 'OFFER_ACCEPTANCE' && placedStudents !== 'ANY_JOB' && !mine.placed

  return (
    <div className="mt-5 flex flex-wrap gap-3 border-t border-slate-200 pt-5">
      {mine.acceptanceProblem ? (
        <div className="w-full text-sm text-slate-700">
          <p>{mine.acceptanceProblem}. You can still decline this offer.</p>
          <TextLink to="/student/placement-policy" className="mt-2 inline-block">
            View the placement policy
          </TextLink>
        </div>
      ) : (
        <ConfirmAction
          label="Accept offer"
          title={`Accept the offer of ${offer.companyName}?`}
          description={`${offer.jobTitle}, ${formatSalary(offer.annualCompensation)}, joining on ${formatDate(offer.joiningDate)}. The company will be told. You cannot take this back.${becomesPlaced ? ' From then on you count as placed, and the placement policy limits what else you can apply for.' : ''}`}
          confirmLabel="Accept this offer"
          success="Offer accepted"
          run={() => acceptOffer(offer.id)}
          {...actions}
        />
      )}
      <FormAction
        label="Decline"
        variant="secondary"
        title={`Decline the offer of ${offer.companyName}?`}
        description="The company will be told. You cannot take this back."
        confirmLabel="Decline this offer"
        cancelLabel="Keep offer"
        success="Offer declined"
        initialValues={{ reason: '' }}
        validate={() => ({})}
        run={(values) => declineOffer(offer.id, values)}
        {...actions}
      >
        {(field) => (
          <TextField
            label="Reason"
            optional
            multiline
            rows={3}
            maxLength={500}
            hint="The company and the placement office can read it."
            {...field('reason')}
          />
        )}
      </FormAction>
    </div>
  )
}

export default function OfferDetailsPage() {
  const { id } = useParams()
  const request = useFetch(
    useCallback(async () => {
      const [offer, mine] = await Promise.all([getMyOffer(id), getMyPolicy()])
      return { offer, mine }
    }, [id]),
  )

  return (
    <>
      <TextLink to="/student/offers" className="mb-4 inline-block text-sm">
        Back to my offers
      </TextLink>
      <AsyncContent request={request} label="Loading offer">
        {({ offer, mine }) => (
          <>
            <PageHeader title={offer.jobTitle} description={offer.companyName} />
            <OfferDetails offer={offer} showStudent={false}>
              {offer.status === 'RELEASED' && <Decision offer={offer} mine={mine} request={request} />}
            </OfferDetails>
          </>
        )}
      </AsyncContent>
    </>
  )
}
