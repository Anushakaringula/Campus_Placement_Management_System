import { Check, X } from 'lucide-react'
import { APPLICATION_STATUSES } from '../utils/applications'

const STEPS = {
  APPLIED: ['APPLIED', 'SHORTLISTED', 'SELECTED'],
  SHORTLISTED: ['APPLIED', 'SHORTLISTED', 'SELECTED'],
  SELECTED: ['APPLIED', 'SHORTLISTED', 'SELECTED'],
  // The database keeps only the current status, so we cannot say whether the
  // applicant had been shortlisted before one of these.
  REJECTED: ['APPLIED', 'REJECTED'],
  WITHDRAWN: ['APPLIED', 'WITHDRAWN'],
}

export default function ApplicationProgress({ status }) {
  const steps = STEPS[status]
  const current = steps.indexOf(status)
  const stopped = status === 'REJECTED' || status === 'WITHDRAWN'

  return (
    <ol className="space-y-3">
      {steps.map((step, index) => {
        const reached = index <= current
        const Icon = stopped && index === current ? X : Check
        return (
          <li
            key={step}
            aria-current={index === current ? 'step' : undefined}
            className={`flex items-center gap-3 text-sm ${reached ? 'font-medium text-slate-900' : 'text-slate-500'}`}
          >
            <span
              className={`flex size-6 shrink-0 items-center justify-center rounded-full ${
                reached ? (Icon === X ? 'bg-slate-500 text-white' : 'bg-navy-800 text-white') : 'border border-slate-300'
              }`}
            >
              {reached && <Icon className="size-3.5" aria-hidden="true" />}
            </span>
            {APPLICATION_STATUSES[step].label}
            {!reached && <span className="sr-only">(not reached)</span>}
          </li>
        )
      })}
    </ol>
  )
}
