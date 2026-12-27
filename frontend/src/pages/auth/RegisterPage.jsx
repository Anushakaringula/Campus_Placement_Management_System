import { useState } from 'react'
import { Link } from 'react-router'
import { register } from '../../api/auth'
import Button from '../../components/Button'
import FormAlert from '../../components/FormAlert'
import TextField from '../../components/TextField'
import { useForm } from '../../hooks/useForm'
import AuthLayout from '../../layouts/AuthLayout'
import { validateRegistration } from '../../utils/validation'

export default function RegisterPage() {
  const [sentTo, setSentTo] = useState('')

  const { field, formError, submitting, handleSubmit } = useForm({
    initialValues: { name: '', email: '' },
    validate: validateRegistration,
    onSubmit: async (values) => {
      await register(values)
      setSentTo(values.email.trim())
    },
  })

  return (
    <AuthLayout
      title="Create a student account"
      description="Company and placement office accounts are issued by the college."
      footer={
        <>
          Already registered?{' '}
          <Link to="/login" className="font-medium text-navy-700 underline-offset-4 hover:underline">
            Log in
          </Link>
        </>
      }
    >
      {sentTo ? (
        <div role="status" className="space-y-2 text-sm text-slate-700">
          <p className="font-medium text-slate-900">Check your email</p>
          <p>
            We have sent an email to <span className="font-medium break-all">{sentTo}</span>. Open its link to choose a
            password and finish. The link works once and for 24 hours.
          </p>
          <p>If nothing arrives, check your spam folder, or register again to get a new link.</p>
          <button
            type="button"
            onClick={() => setSentTo('')}
            className="font-medium text-navy-700 underline-offset-4 hover:underline"
          >
            Use another address
          </button>
        </div>
      ) : (
        <form onSubmit={handleSubmit} noValidate className="space-y-5">
          <FormAlert message={formError} />
          <TextField label="Full name" autoComplete="name" {...field('name')} />
          <TextField
            label="Email"
            type="email"
            autoComplete="email"
            hint="We send a link to this address to confirm it"
            {...field('email')}
          />
          <Button type="submit" loading={submitting} className="w-full">
            {submitting ? 'Sending' : 'Send confirmation link'}
          </Button>
        </form>
      )}
    </AuthLayout>
  )
}
