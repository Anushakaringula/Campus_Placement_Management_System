import { getPolicy } from '../../api/policy'
import AsyncContent from '../../components/AsyncContent'
import Card from '../../components/Card'
import DetailList from '../../components/DetailList'
import PageHeader from '../../components/PageHeader'
import TextLink from '../../components/TextLink'
import { useFetch } from '../../hooks/useFetch'
import { formatDateTime } from '../../utils/format'
import { policySettings } from '../../utils/policy'
import PolicyForm from './PolicyForm'

const EFFECTS = [
  ['New applications', 'Checked by the new policy, also on a page that was opened before.'],
  ['Applications already sent', 'Continue. Companies can still shortlist, select and release offers.'],
  ['Offers waiting for an answer', 'Stay. The maximum is checked when the student accepts.'],
  ['Accepted offers', 'Stay, even if a student now has more than the new maximum.'],
]

export default function PolicyPage() {
  const request = useFetch(getPolicy)

  return (
    <>
      <PageHeader
        title="Placement policies"
        description="Who can apply, and how many offers a student can accept. The rules are checked each time a student applies or accepts."
      />
      <AsyncContent request={request} label="Loading placement policy">
        {(policy) => (
          <div className="space-y-5">
            <div className="grid items-start gap-5 lg:grid-cols-2">
              <Card
                title="Current policy"
                description={
                  policy.updatedAt
                    ? `Last changed on ${formatDateTime(policy.updatedAt)} by ${policy.updatedBy}`
                    : 'Never changed. These are the default values.'
                }
                action={
                  <TextLink to="/tpo/audit-logs?resourceType=PLACEMENT_POLICY" className="shrink-0 text-sm">
                    View history
                  </TextLink>
                }
              >
                <DetailList items={policySettings(policy)} />
              </Card>
              <Card title="What a change affects" description="Nothing that was already decided is taken back.">
                <DetailList stacked items={EFFECTS} />
              </Card>
            </div>
            <Card
              title="Change the policy"
              description="The default values and examples only show how the system works. They are not an official policy of your institute."
            >
              {/* The key fills the form again with the saved values. */}
              <PolicyForm key={policy.version} policy={policy} onSaved={request.setData} onConflict={request.reload} />
            </Card>
          </div>
        )}
      </AsyncContent>
    </>
  )
}
