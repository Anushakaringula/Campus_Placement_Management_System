import { useId } from 'react'

/**
 * Several choices from a list. options: [value, label] pairs, and `value` is the array of chosen values.
 * onChange gets { target: { value } } like an input, so it works with field() from useForm.
 */
export default function CheckboxGroup({
  label,
  name,
  options,
  value,
  onChange,
  error,
  hint,
  optional = false,
  columns = '',
}) {
  const id = useId()
  const message = error || hint
  const toggle = (option) =>
    onChange({ target: { value: value.includes(option) ? value.filter((v) => v !== option) : [...value, option] } })

  return (
    <fieldset aria-describedby={message ? `${id}-message` : undefined}>
      <legend className="text-sm font-medium text-slate-700">
        {label}
        {optional && <span className="ml-1 font-normal text-slate-500">(optional)</span>}
      </legend>
      <div className={`mt-2 ${columns || 'flex flex-wrap gap-x-5 gap-y-2'}`}>
        {options.map(([option, text]) => (
          <label key={option} className="flex min-w-0 items-start gap-2 text-sm text-slate-700">
            <input
              type="checkbox"
              name={name}
              value={option}
              checked={value.includes(option)}
              onChange={() => toggle(option)}
              className="mt-0.5 size-4 shrink-0 accent-navy-700"
            />
            <span className="min-w-0 break-words">{text}</span>
          </label>
        ))}
      </div>
      {message && (
        <p id={`${id}-message`} className={`mt-1.5 text-xs ${error ? 'text-red-700' : 'text-slate-500'}`}>
          {message}
        </p>
      )}
    </fieldset>
  )
}
