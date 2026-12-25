import { useState } from 'react'
import { Link } from 'react-router'
import { requestPasswordReset } from '../../api/auth'
import Button from '../../components/Button'
import FormAlert from '../../components/FormAlert'
import TextField from '../../components/TextField'
import { useForm } from '../../hooks/useForm'
import AuthLayout from '../../layouts/AuthLayout'
import { validateForgotPassword } from '../../utils/validation'

export default function ForgotPasswordPage() {
  const [message, setMessage] = useState('')

  const { field, formError, submitting, handleSubmit } = useForm({
    initialValues: { email: '' },
    validate: validateForgotPassword,
    onSubmit: async (values) => setMessage((await requestPasswordReset(values)).message),
  })

  return (
    <AuthLayout
      title="Forgot your password?"
      description="Enter the email of your student, company or placement office account."
      footer={
        <Link to="/login" className="font-medium text-navy-700 underline-offset-4 hover:underline">
          Back to login
        </Link>
      }
    >
      {message ? (
        <div role="status" className="space-y-2 text-sm text-slate-700">
          <p className="font-medium text-slate-900">Check your email</p>
          <p>{message}</p>
          <p>The link works once and only for a short time. If nothing arrives, check your spam folder.</p>
        </div>
      ) : (
        <form onSubmit={handleSubmit} noValidate className="space-y-5">
          <FormAlert message={formError} />
          <TextField label="Email" type="email" autoComplete="email" {...field('email')} />
          <Button type="submit" loading={submitting} className="w-full">
            {submitting ? 'Sending' : 'Send reset link'}
          </Button>
        </form>
      )}
    </AuthLayout>
  )
}
