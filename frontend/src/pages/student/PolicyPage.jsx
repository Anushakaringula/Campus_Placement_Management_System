import { getMyPolicy } from '../../api/policy'
import AsyncContent from '../../components/AsyncContent'
import Badge from '../../components/Badge'
import Card from '../../components/Card'
import DetailList from '../../components/DetailList'
import PageHeader from '../../components/PageHeader'
import StatList from '../../components/StatList'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'
import { formatTimestampDate } from '../../utils/format'
import { policyMeaning, policySettings } from '../../utils/policy'

export default function PolicyPage() {
  const request = useFetch(getMyPolicy)

  return (
    <>
      <PageHeader title="Placement policy" description="The rules of the placement office for applying and accepting offers." />
      <AsyncContent request={request} label="Loading placement policy">
        {(mine) => {
          const { policy, standing, placed } = mine
          return (
            <div className="max-w-4xl space-y-5">
              <Card
                title="What it means for you"
                action={<Badge tone={placed ? 'success' : 'neutral'}>{placed ? 'Placed' : 'Not placed'}</Badge>}
              >
                <ul className="list-disc space-y-1.5 pl-5 text-sm text-slate-700">
                  {policyMeaning(mine).map((sentence) => (
                    <li key={sentence}>{sentence}</li>
                  ))}
                </ul>
                <p className="mt-4 text-sm text-slate-600">
                  Each job also has its own rules. Its page shows all of them, compared with your profile.
                </p>
              </Card>
              <Card
                title="Your selections and offers"
                action={
                  <TextLink to="/student/offers" className="text-sm">
                    View offers
                  </TextLink>
                }
              >
                <StatList
                  items={[
                    ['Selections', standing.selections],
                    ['Offers waiting', standing.pending],
                    ['Accepted', standing.accepted],
                    ['Declined', standing.declined],
                    ['Expired', standing.expired],
                    ['Revoked', standing.revoked],
                  ]}
                />
              </Card>
              <Card
                title="Present rules"
                description={
                  policy.updatedAt ? `Last changed on ${formatTimestampDate(policy.updatedAt)}` : undefined
                }
              >
                <DetailList items={policySettings(policy)} />
                <p className="mt-5 border-t border-slate-200 pt-4 text-sm text-slate-600">
                  A change of these rules never affects applications that you already sent or offers that you already accepted.
                </p>
              </Card>
            </div>
          )
        }}
      </AsyncContent>
    </>
  )
}
