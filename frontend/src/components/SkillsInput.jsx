import { useId, useState } from 'react'
import { X } from 'lucide-react'
import { addSkills, MAX_SKILLS, SKILL_SUGGESTIONS } from '../utils/skills'
import Button from './Button'

/**
 * A list of skills with suggestions. `value` is the array of skills.
 * onChange gets { target: { value } } like an input, so it works with field() from useForm.
 */
export default function SkillsInput({ label, name, value, onChange, error, hint, optional = false }) {
  const id = useId()
  const [text, setText] = useState('')
  const message = error || hint

  const change = (skills) => onChange({ target: { value: skills } })
  const add = () => {
    if (text.trim()) change(addSkills(value, text))
    setText('')
  }

  return (
    <div>
      <label htmlFor={id} className="block text-sm font-medium text-slate-700">
        {label}
        {optional && <span className="ml-1 font-normal text-slate-500">(optional)</span>}
      </label>
      <div className="mt-1.5 flex gap-2">
        <input
          id={id}
          name={name}
          value={text}
          list={`${id}-suggestions`}
          autoComplete="off"
          maxLength={50}
          disabled={value.length >= MAX_SKILLS}
          aria-invalid={Boolean(error)}
          aria-describedby={message ? `${id}-message` : undefined}
          placeholder="Such as Java"
          onChange={(event) => setText(event.target.value)}
          // Text that was typed but not added yet would otherwise be lost when saving.
          onBlur={add}
          onKeyDown={(event) => {
            if (event.key !== 'Enter' && event.key !== ',') return
            event.preventDefault()
            add()
          }}
          className="block w-full min-w-0 rounded-md border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 shadow-xs placeholder:text-slate-400 focus:outline-2 focus:outline-offset-0 focus:outline-navy-600 disabled:bg-slate-50"
        />
        <Button variant="secondary" onClick={add}>
          Add
        </Button>
        <datalist id={`${id}-suggestions`}>
          {SKILL_SUGGESTIONS.map((skill) => (
            <option key={skill} value={skill} />
          ))}
        </datalist>
      </div>
      {message && (
        <p id={`${id}-message`} className={`mt-1.5 text-xs ${error ? 'text-red-700' : 'text-slate-500'}`}>
          {message}
        </p>
      )}
      {value.length > 0 && (
        <ul aria-label={`${label}: chosen`} className="mt-3 flex flex-wrap gap-2">
          {value.map((skill) => (
            <li
              key={skill}
              className="flex min-w-0 items-center gap-1 rounded-md bg-slate-100 py-1 pr-1 pl-2.5 text-sm text-slate-800"
            >
              <span className="min-w-0 break-all">{skill}</span>
              <button
                type="button"
                aria-label={`Remove ${skill}`}
                onClick={() => change(value.filter((other) => other !== skill))}
                className="rounded p-0.5 text-slate-500 hover:bg-slate-200 hover:text-slate-900"
              >
                <X className="size-3.5" aria-hidden="true" />
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}
