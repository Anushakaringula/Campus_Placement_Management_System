import { useEffect, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router'
import toast from 'react-hot-toast'
import { resetPassword } from '../../api/auth'
import Button from '../../components/Button'
import FormAlert from '../../components/FormAlert'
import PasswordField from '../../components/PasswordField'
import { buttonClass } from '../../components/buttonStyles'
import { useAuth } from '../../hooks/useAuth'
import { useForm } from '../../hooks/useForm'
import AuthLayout from '../../layouts/AuthLayout'
import { getFieldErrors } from '../../utils/errors'
import { validateNewPassword } from '../../utils/validation'

export default function ResetPasswordPage() {
  const navigate = useNavigate()
  const { logout } = useAuth()
  const [params] = useSearchParams()
  const [token] = useState(() => params.get('token') ?? '')
  const [linkError, setLinkError] = useState(token ? '' : 'This page needs a reset link. Open the link in your email again.')

  // The token now lives only in this page's memory. Removing it from the address
  // keeps it out of the browser history, screenshots and copied addresses.
  useEffect(() => {
    if (params.has('token')) navigate('/reset-password', { replace: true })
  }, [params, navigate])

  const { field, formError, submitting, handleSubmit } = useForm({
    initialValues: { password: '', confirmPassword: '' },
    validate: validateNewPassword,
    onSubmit: async ({ password }) => {
      try {
        await resetPassword({ token, password })
      } catch (error) {
        const { token: badLink } = getFieldErrors(error)
        if (!badLink) throw error
        setLinkError(badLink)
        return
      }
      // This tab may be signed in, and login is skipped for signed-in users.
      logout()
      toast.success('Password changed. Log in with your new password.')
      navigate('/login', { replace: true })
    },
  })

  return (
    <AuthLayout
      title="Choose a new password"
      description="You will be signed out everywhere and can then log in with the new password."
      footer={
        <Link to="/login" className="font-medium text-navy-700 underline-offset-4 hover:underline">
          Back to login
        </Link>
      }
    >
      {linkError ? (
        <div className="space-y-5">
          <FormAlert message={linkError} />
          <Link to="/forgot-password" className={buttonClass('primary', 'w-full')}>
            Request a new link
          </Link>
        </div>
      ) : (
        <form onSubmit={handleSubmit} noValidate className="space-y-5">
          <FormAlert message={formError} />
          <PasswordField label="New password" autoComplete="new-password" hint="8 to 64 characters" {...field('password')} />
          <PasswordField label="Confirm password" autoComplete="new-password" {...field('confirmPassword')} />
          <Button type="submit" loading={submitting} className="w-full">
            {submitting ? 'Changing password' : 'Change password'}
          </Button>
        </form>
      )}
    </AuthLayout>
  )
}
