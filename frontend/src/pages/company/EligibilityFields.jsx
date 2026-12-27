import { getBranches } from '../../api/branches'
import CheckboxGroup from '../../components/CheckboxGroup'
import SkillsInput from '../../components/SkillsInput'
import TextField from '../../components/TextField'
import { useFetch } from '../../hooks/useFetch'
import { nearbyYears } from '../../utils/validation'

const BRANCH_HINTS = {
  loading: 'Loading branches',
  error: 'The branches could not be loaded. Reload the page to choose some.',
}

/** The eligibility rules of a job. Saved choices stay listed even if they are no longer offered. */
export default function EligibilityFields({ job, field }) {
  const { status, data } = useFetch(getBranches)
  const branches = data ?? job?.eligibleBranches ?? []
  const years = nearbyYears(job?.graduationYears)

  return (
    <section aria-labelledby="eligibility-heading" className="space-y-5 border-t border-slate-200 pt-5">
      <div>
        <h2 id="eligibility-heading" className="text-sm font-semibold text-slate-900">
          Who can apply
        </h2>
        <p className="mt-0.5 text-sm text-slate-500">
          Every rule is optional. Leave one empty and it does not restrict anyone. The placement policy of the
          placement office applies as well.
        </p>
      </div>
      <CheckboxGroup
        label="Branches"
        optional
        columns="grid gap-x-5 gap-y-2 sm:grid-cols-2"
        options={branches.map(({ code, name }) => [code, `${name} (${code})`])}
        hint={BRANCH_HINTS[status] ?? 'Choose none to accept every branch'}
        {...field('eligibleBranches')}
      />
      <CheckboxGroup
        label="Graduation years"
        optional
        options={years.map((year) => [year, year])}
        hint="Choose none to accept every year"
        {...field('graduationYears')}
      />
      <div className="grid gap-5 sm:grid-cols-2">
        <TextField label="Minimum CGPA" optional inputMode="decimal" hint="Out of 10" {...field('minimumCgpa')} />
        <TextField
          label="Minimum 10th percentage"
          optional
          inputMode="decimal"
          hint="Out of 100"
          {...field('minimumTenthPercentage')}
        />
        <TextField
          label="Minimum 12th / PUC / Diploma percentage"
          optional
          inputMode="decimal"
          hint="Applies to whichever of them the student completed"
          {...field('minimumPreDegreePercentage')}
        />
        <TextField
          label="Maximum active backlogs"
          optional
          inputMode="numeric"
          hint="Not cleared yet. 0 means none allowed."
          {...field('maximumActiveBacklogs')}
        />
        <TextField
          label="Maximum total backlogs"
          optional
          inputMode="numeric"
          hint="Including cleared ones. 0 means the student never had one."
          {...field('maximumTotalBacklogs')}
        />
      </div>
      <SkillsInput
        label="Required skills"
        optional
        hint="A student needs all of them. Students declare skills themselves, so check them in your own rounds."
        {...field('requiredSkills')}
      />
    </section>
  )
}
