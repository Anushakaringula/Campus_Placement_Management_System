import { Link, useNavigate } from 'react-router'
import toast from 'react-hot-toast'
import { register } from '../../api/auth'
import Button from '../../components/Button'
import FormAlert from '../../components/FormAlert'
import PasswordField from '../../components/PasswordField'
import TextField from '../../components/TextField'
import { useForm } from '../../hooks/useForm'
import AuthLayout from '../../layouts/AuthLayout'
import { validateRegistration } from '../../utils/validation'

export default function RegisterPage() {
  const navigate = useNavigate()

  const { field, formError, submitting, handleSubmit } = useForm({
    initialValues: { name: '', email: '', password: '', confirmPassword: '' },
    validate: validateRegistration,
    onSubmit: async (values) => {
      const account = await register(values)
      toast.success('Account created. You can log in now.')
      navigate('/login', { replace: true, state: { registeredEmail: account.email } })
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
      <form onSubmit={handleSubmit} noValidate className="space-y-5">
        <FormAlert message={formError} />
        <TextField label="Full name" autoComplete="name" {...field('name')} />
        <TextField label="Email" type="email" autoComplete="email" {...field('email')} />
        <PasswordField label="Password" autoComplete="new-password" hint="8 to 64 characters" {...field('password')} />
        <PasswordField label="Confirm password" autoComplete="new-password" {...field('confirmPassword')} />
        <Button type="submit" loading={submitting} className="w-full">
          {submitting ? 'Creating account' : 'Create account'}
        </Button>
      </form>
    </AuthLayout>
  )
}
