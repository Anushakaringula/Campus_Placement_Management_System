import { CircleCheck, CircleX } from 'lucide-react'

/** Every rule of the job compared with this student. The backend decides what passes. */
export default function EligibilityBreakdown({ criteria }) {
  const passed = criteria.filter((criterion) => criterion.passed).length

  return (
    <div className="mt-5 border-t border-slate-200 pt-4">
      <h3 className="text-sm font-medium text-slate-900">
        {passed} of {criteria.length} requirements met
      </h3>
      <ul aria-label="Eligibility breakdown" className="mt-2 divide-y divide-slate-100">
        {criteria.map((criterion) => {
          const Icon = criterion.passed ? CircleCheck : CircleX
          return (
            <li key={criterion.rule} className="flex gap-3 py-3 text-sm">
              <Icon
                className={`mt-0.5 size-4 shrink-0 ${criterion.passed ? 'text-emerald-600' : 'text-red-600'}`}
                aria-hidden="true"
              />
              <div className="min-w-0 flex-1">
                <p className="flex justify-between gap-3 font-medium text-slate-900">
                  {criterion.label}
                  <span className={`shrink-0 text-xs ${criterion.passed ? 'text-emerald-700' : 'text-red-700'}`}>
                    {criterion.passed ? 'Met' : 'Not met'}
                  </span>
                </p>
                <p className="mt-0.5 break-words text-slate-600">Required: {criterion.required}</p>
                <p className="break-words text-slate-600">Yours: {criterion.actual ?? 'Not provided'}</p>
              </div>
            </li>
          )
        })}
      </ul>
    </div>
  )
}
