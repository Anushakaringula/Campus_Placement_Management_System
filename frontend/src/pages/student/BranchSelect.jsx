import { getBranches } from '../../api/branches'
import SelectField from '../../components/SelectField'
import { useFetch } from '../../hooks/useFetch'

/** `profile` is the saved one. An older profile can have a branch text that is not in the list. */
export default function BranchSelect({ profile, ...props }) {
  const { status, data: branches, reload } = useFetch(getBranches)
  const options = (branches ?? []).map(({ code, name }) => [code, `${code} - ${name}`])

  // Keeps the saved value visible while the list loads, or if it is not a standard branch.
  if (profile && !options.some(([code]) => code === profile.branch)) {
    options.unshift([
      profile.branch,
      profile.branchName ? `${profile.branch} - ${profile.branchName}` : `${profile.branch} (not in the list)`,
    ])
  }

  return (
    <div>
      <SelectField label="Branch" placeholder="Choose your branch" options={options} {...props} />
      {status === 'error' && (
        <button type="button" onClick={reload} className="mt-1.5 text-xs font-medium text-red-700 underline">
          The branches could not be loaded. Try again
        </button>
      )}
    </div>
  )
}
