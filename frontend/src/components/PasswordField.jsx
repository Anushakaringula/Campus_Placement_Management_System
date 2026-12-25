import { useState } from 'react'
import { Eye, EyeOff } from 'lucide-react'
import TextField from './TextField'

export default function PasswordField(props) {
  const [visible, setVisible] = useState(false)
  const Icon = visible ? EyeOff : Eye

  return (
    <TextField
      {...props}
      type={visible ? 'text' : 'password'}
      trailing={
        <button
          type="button"
          onClick={() => setVisible((v) => !v)}
          aria-label={`${visible ? 'Hide' : 'Show'} ${props.label.toLowerCase()}`}
          className="absolute inset-y-0 right-0 flex w-10 items-center justify-center rounded-md text-slate-500 hover:text-slate-700"
        >
          <Icon className="size-4" aria-hidden="true" />
        </button>
      }
    />
  )
}
