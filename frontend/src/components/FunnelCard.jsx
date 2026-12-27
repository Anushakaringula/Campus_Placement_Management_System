import { funnelStages } from '../utils/analytics'
import BarChart from './BarChart'
import Card from './Card'

const share = (part, whole) => (whole > 0 ? `${((100 * part) / whole).toFixed(1)}%` : '–')

/** The chart and the same numbers as a list. */
export default function FunnelCard({ funnel }) {
  const stages = funnelStages(funnel)

  return (
    <Card title="Recruitment funnel" description="Counts applications. Each stage is a part of the one before.">
      <BarChart
        label="Bar chart of the recruitment funnel. The list below has the same numbers."
        horizontal
        categories={stages.map(([name]) => name)}
        series={[{ label: 'Applications', values: stages.map(([, count]) => count) }]}
      />
      <dl className="mt-4 divide-y divide-slate-100 text-sm">
        {stages.map(([name, count], i) => (
          <div key={name} className="flex justify-between gap-4 py-2">
            <dt className="text-slate-700">{name}</dt>
            <dd className="text-slate-900 tabular-nums">
              <span className="font-medium">{count}</span>
              {i > 0 && (
                <span className="ml-2 text-slate-500">{share(count, stages[i - 1][1])} of the stage before</span>
              )}
            </dd>
          </div>
        ))}
      </dl>
    </Card>
  )
}
