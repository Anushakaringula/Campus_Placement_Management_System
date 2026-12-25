import { Link, useLocation } from 'react-router'
import Button from '../../components/Button'
import FormAlert from '../../components/FormAlert'
import PasswordField from '../../components/PasswordField'
import TextField from '../../components/TextField'
import { useAuth } from '../../hooks/useAuth'
import { useForm } from '../../hooks/useForm'
import AuthLayout from '../../layouts/AuthLayout'
import { validateLogin } from '../../utils/validation'

export default function LoginPage() {
  const { login } = useAuth()
  const registeredEmail = useLocation().state?.registeredEmail ?? ''

  // GuestRoute redirects to the right dashboard as soon as login succeeds.
  const { field, formError, submitting, handleSubmit } = useForm({
    initialValues: { email: registeredEmail, password: '' },
    validate: validateLogin,
    onSubmit: login,
  })

  return (
    <AuthLayout
      title="Log in"
      description="Use your student, company or placement office account."
      footer={
        <>
          New student?{' '}
          <Link to="/register" className="font-medium text-navy-700 underline-offset-4 hover:underline">
            Create an account
          </Link>
        </>
      }
    >
      <form onSubmit={handleSubmit} noValidate className="space-y-5">
        <FormAlert message={formError} />
        <TextField label="Email" type="email" autoComplete="email" {...field('email')} />
        <PasswordField label="Password" autoComplete="current-password" {...field('password')} />
        <p className="text-right text-sm">
          <Link to="/forgot-password" className="font-medium text-navy-700 underline-offset-4 hover:underline">
            Forgot password?
          </Link>
        </p>
        <Button type="submit" loading={submitting} className="w-full">
          {submitting ? 'Logging in' : 'Log in'}
        </Button>
      </form>
    </AuthLayout>
  )
}
