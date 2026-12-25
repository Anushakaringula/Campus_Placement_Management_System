/** options: [value, label] pairs. An empty value means "no filter". */
export default function SelectFilter({ label, allLabel, options, value, onChange }) {
  return (
    <select
      value={value}
      onChange={(event) => onChange(event.target.value)}
      aria-label={label}
      className="max-w-full rounded-md border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:outline-2 focus:outline-offset-0 focus:outline-navy-600"
    >
      <option value="">{allLabel}</option>
      {options.map(([key, text]) => (
        <option key={key} value={key}>
          {text}
        </option>
      ))}
    </select>
  )
}
