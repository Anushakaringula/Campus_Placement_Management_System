import { useEffect, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router'
import toast from 'react-hot-toast'
import Button from '../../components/Button'
import FormAlert from '../../components/FormAlert'
import PasswordField from '../../components/PasswordField'
import { buttonClass } from '../../components/buttonStyles'
import { useAuth } from '../../hooks/useAuth'
import { useForm } from '../../hooks/useForm'
import { getFieldErrors } from '../../utils/errors'
import { validateNewPassword } from '../../utils/validation'

/** Chooses a password with the token of an email link. `path` is the page itself, `newLink` where to get another email. */
export default function NewPasswordForm({ path, save, button, savingText, done, newLink }) {
  const navigate = useNavigate()
  const { logout } = useAuth()
  const [params] = useSearchParams()
  const [token] = useState(() => params.get('token') ?? '')
  const [linkError, setLinkError] = useState(
    token ? '' : 'This page needs the link from an email. Open the link in your email again.',
  )

  // The token now lives only in this page's memory. Removing it from the address
  // keeps it out of the browser history, screenshots and copied addresses.
  useEffect(() => {
    if (params.has('token')) navigate(path, { replace: true })
  }, [params, navigate, path])

  const { field, formError, submitting, handleSubmit } = useForm({
    initialValues: { password: '', confirmPassword: '' },
    validate: validateNewPassword,
    onSubmit: async ({ password }) => {
      try {
        await save({ token, password })
      } catch (error) {
        const { token: badLink } = getFieldErrors(error)
        if (!badLink) throw error
        setLinkError(badLink)
        return
      }
      // This tab may be signed in, and login is skipped for signed-in users.
      logout()
      toast.success(done)
      navigate('/login', { replace: true })
    },
  })

  if (linkError) {
    return (
      <div className="space-y-5">
        <FormAlert message={linkError} />
        <Link to={newLink.to} className={buttonClass('primary', 'w-full')}>
          {newLink.label}
        </Link>
      </div>
    )
  }

  return (
    <form onSubmit={handleSubmit} noValidate className="space-y-5">
      <FormAlert message={formError} />
      <PasswordField label="New password" autoComplete="new-password" hint="8 to 64 characters" {...field('password')} />
      <PasswordField label="Confirm password" autoComplete="new-password" {...field('confirmPassword')} />
      <Button type="submit" loading={submitting} className="w-full">
        {submitting ? savingText : button}
      </Button>
    </form>
  )
}
