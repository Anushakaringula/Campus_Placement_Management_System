import { useState } from 'react'
import toast from 'react-hot-toast'
import { updatePolicy } from '../../api/policy'
import Button from '../../components/Button'
import CheckboxGroup from '../../components/CheckboxGroup'
import ConfirmDialog from '../../components/ConfirmDialog'
import FormAlert from '../../components/FormAlert'
import SelectField from '../../components/SelectField'
import TextField from '../../components/TextField'
import { useForm } from '../../hooks/useForm'
import { getErrorMessage } from '../../utils/errors'
import { PLACED_STUDENT_RULES, PLACEMENT_STARTS, policyChanges, toPolicyForm, toPolicyRequest } from '../../utils/policy'
import { nearbyYears, validatePolicy } from '../../utils/validation'

/** The example follows the chosen option. */
const START_EXAMPLES = {
  SELECTION:
    'Company A selects Ravi. From that moment Ravi counts as placed, even if Ravi later declines the offer or the company never releases one.',
  OFFER_ACCEPTANCE:
    'Company A selects Ravi and releases an offer. Ravi can still apply elsewhere, and counts as placed only after accepting. If Ravi declines, or the offer expires or is revoked, Ravi is not placed.',
}
const PLACED_EXAMPLES = {
  NO_JOBS: 'Ravi is placed. Every other job shows Ravi the reason and no Apply button.',
  DREAM_JOBS: 'Ravi is placed. A job that meets the conditions below is open to Ravi. All other jobs are not.',
  ANY_JOB: 'Ravi is placed and can apply like everybody else.',
}
const VERIFICATION_EXAMPLES = {
  true: 'Sita created a profile yesterday. Sita can apply after the placement office has verified it.',
  false:
    'Sita created a profile yesterday and can apply at once, so companies may see unverified marks. A profile that you returned for correction still cannot be used.',
}

function Setting({ title, explanation, example, children }) {
  return (
    <section className="grid gap-x-8 gap-y-4 border-b border-slate-200 pb-6 lg:grid-cols-2">
      <div>
        <h3 className="text-sm font-semibold text-slate-900">{title}</h3>
        <p className="mt-1 text-sm text-slate-600">{explanation}</p>
        <div className="mt-4 space-y-4">{children}</div>
      </div>
      <p className="self-start rounded-md bg-slate-50 p-4 text-sm text-slate-700">
        <span className="font-medium text-slate-900">Example: </span>
        {example}
      </p>
    </section>
  )
}

/** `onConflict` reloads the page, because another officer has changed the policy in the meantime. */
export default function PolicyForm({ policy, onSaved, onConflict }) {
  // While the dialog is open: { changes, answer }. answer(true) goes on with the save.
  const [question, setQuestion] = useState(null)
  const ask = (changes) => new Promise((answer) => setQuestion({ changes, answer }))
  const reply = (yes) => {
    setQuestion(null)
    question.answer(yes)
  }

  const save = async (form) => {
    const request = toPolicyRequest(form, policy.version)
    const changes = policyChanges(policy, request)
    if (changes.length === 0) {
      toast('Nothing has changed')
      return
    }
    if (!(await ask(changes))) return
    try {
      onSaved(await updatePolicy(request))
      toast.success('Placement policy saved')
    } catch (error) {
      if (error.response?.status !== 409) throw error
      toast.error(getErrorMessage(error))
      onConflict()
    }
  }

  const { field, formError, submitting, handleSubmit } = useForm({
    initialValues: toPolicyForm(policy),
    validate: validatePolicy,
    onSubmit: save,
  })
  const start = field('placementStartsAt').value
  const placed = field('placedStudents').value
  const maximum = field('maximumAcceptedOffers').value.trim() || null
  const years = nearbyYears(policy.graduationYears)

  return (
    <form onSubmit={handleSubmit} noValidate className="space-y-6">
      <FormAlert message={formError} />
      <Setting
        title="When restrictions begin"
        explanation="The moment from which a student counts as placed. The next setting says what this means."
        example={START_EXAMPLES[start]}
      >
        <SelectField
          label="A student counts as placed from"
          options={Object.entries(PLACEMENT_STARTS)}
          {...field('placementStartsAt')}
        />
      </Setting>
      <Setting
        title="Placed students"
        explanation="What a placed student can still apply for. Applications that were sent before are not affected."
        example={PLACED_EXAMPLES[placed]}
      >
        <SelectField
          label="Placed students can apply for"
          options={Object.entries(PLACED_STUDENT_RULES)}
          {...field('placedStudents')}
        />
      </Setting>
      {placed === 'DREAM_JOBS' && (
        <Setting
          title="Dream jobs"
          explanation="A dream job is recognised by its advertised salary. Set one condition or both. If both are set, a job must meet both."
          example="Ravi accepted ₹8,00,000 per year. With a minimum salary of ₹10,00,000 and an increase of 50%, a dream job must pay at least ₹12,00,000: this is 50% more than ₹8,00,000, and also above ₹10,00,000."
        >
          <TextField
            label="Minimum salary (INR per year)"
            optional
            inputMode="decimal"
            hint="Only digits, such as 1000000 for ₹10,00,000"
            {...field('dreamMinimumSalary')}
          />
          <TextField
            label="Minimum increase over the accepted package (%)"
            optional
            inputMode="decimal"
            hint="Compared with the student's best accepted offer. It needs restrictions that begin at acceptance."
            {...field('dreamMinimumIncrease')}
          />
        </Setting>
      )}
      <Setting
        title="Accepted offers"
        explanation="How many offers one student can accept. It is checked at the moment of accepting. A student who has reached the maximum also cannot apply for more jobs."
        example={
          maximum
            ? `The maximum is ${maximum}. Once Ravi has accepted ${maximum}, the Accept button of every other offer is replaced by the reason. Ravi can still decline them.`
            : 'Two companies selected Ravi before the first one released an offer. Ravi can accept both offers.'
        }
      >
        <TextField
          label="Maximum accepted offers per student"
          optional
          inputMode="numeric"
          hint="1 to 20. Leave empty for no limit."
          {...field('maximumAcceptedOffers')}
        />
      </Setting>
      <Setting
        title="Academic verification"
        explanation="Whether the placement office must verify a profile before the student can apply."
        example={VERIFICATION_EXAMPLES[field('verificationRequired').value]}
      >
        <SelectField
          label="Verified profile"
          options={[
            ['true', 'Required to apply'],
            ['false', 'Not required to apply'],
          ]}
          {...field('verificationRequired')}
        />
      </Setting>
      <Setting
        title="Batches"
        explanation="The graduation years that take part in campus placement now. A job can restrict them further, but not extend them."
        example={`Only ${new Date().getFullYear() + 1} is chosen. Students of other years can read the jobs, but cannot apply, even for a job that is open to every year.`}
      >
        <CheckboxGroup
          label="Graduation years"
          optional
          options={years.map((year) => [year, year])}
          hint="Choose none for every batch"
          {...field('graduationYears')}
        />
      </Setting>
      <div className="flex justify-end">
        <Button type="submit" loading={submitting}>
          Review changes
        </Button>
      </div>
      {question && (
        <ConfirmDialog
          title="Change the placement policy?"
          description="It applies at once to new applications and new acceptances. Students to whom it makes a difference are told. Existing applications and accepted offers stay."
          confirmLabel="Save policy"
          onConfirm={() => reply(true)}
          onCancel={() => reply(false)}
        >
          <dl className="max-h-72 space-y-3 overflow-y-auto text-sm">
            {question.changes.map(([label, before, after]) => (
              <div key={label}>
                <dt className="font-medium text-slate-900">{label}</dt>
                <dd className="text-slate-500 line-through">{before}</dd>
                <dd className="text-slate-900">{after}</dd>
              </div>
            ))}
          </dl>
        </ConfirmDialog>
      )}
    </form>
  )
}
