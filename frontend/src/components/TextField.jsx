import { useId } from 'react'

/** Labelled input with hint and error text. `trailing` renders inside the right edge; `multiline` uses a textarea. */
export default function TextField({ label, error, hint, optional = false, trailing, multiline = false, className = '', ...props }) {
  const id = useId()
  const Control = multiline ? 'textarea' : 'input'
  const message = error || hint

  return (
    <div className={className}>
      <label htmlFor={id} className="block text-sm font-medium text-slate-700">
        {label}
        {optional && <span className="ml-1 font-normal text-slate-500">(optional)</span>}
      </label>
      <div className="relative mt-1.5">
        <Control
          id={id}
          aria-invalid={Boolean(error)}
          aria-describedby={message ? `${id}-message` : undefined}
          className={`block w-full rounded-md border bg-white px-3 py-2 text-sm text-slate-900 shadow-xs placeholder:text-slate-400 read-only:bg-slate-50 read-only:text-slate-600 focus:outline-2 focus:outline-offset-0 ${
            trailing ? 'pr-10' : ''
          } ${error ? 'border-red-500 focus:outline-red-500' : 'border-slate-300 focus:outline-navy-600'}`}
          {...props}
        />
        {trailing}
      </div>
      {message && (
        <p id={`${id}-message`} className={`mt-1.5 text-xs ${error ? 'text-red-700' : 'text-slate-500'}`}>
          {message}
        </p>
      )}
    </div>
  )
}
