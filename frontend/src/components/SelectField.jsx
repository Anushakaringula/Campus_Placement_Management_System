import { useId } from 'react'

/** Labelled select for forms. options: [value, label] pairs. `placeholder` is the empty choice, if there is one. */
export default function SelectField({ label, error, hint, optional = false, placeholder, options, ...props }) {
  const id = useId()
  const message = error || hint

  return (
    <div>
      <label htmlFor={id} className="block text-sm font-medium text-slate-700">
        {label}
        {optional && <span className="ml-1 font-normal text-slate-500">(optional)</span>}
      </label>
      <select
        id={id}
        aria-invalid={Boolean(error)}
        aria-describedby={message ? `${id}-message` : undefined}
        className={`mt-1.5 block w-full rounded-md border bg-white px-3 py-2 text-sm text-slate-900 shadow-xs focus:outline-2 focus:outline-offset-0 disabled:bg-slate-50 disabled:text-slate-600 ${
          error ? 'border-red-500 focus:outline-red-500' : 'border-slate-300 focus:outline-navy-600'
        }`}
        {...props}
      >
        {placeholder && <option value="">{placeholder}</option>}
        {options.map(([value, text]) => (
          <option key={value} value={value}>
            {text}
          </option>
        ))}
      </select>
      {message && (
        <p id={`${id}-message`} className={`mt-1.5 text-xs ${error ? 'text-red-700' : 'text-slate-500'}`}>
          {message}
        </p>
      )}
    </div>
  )
}
