import { Link } from 'react-router'
import { confirmRegistration } from '../../api/auth'
import AuthLayout from '../../layouts/AuthLayout'
import NewPasswordForm from './NewPasswordForm'

export default function ConfirmRegistrationPage() {
  return (
    <AuthLayout
      title="Finish your registration"
      description="Your email address is confirmed. Choose a password to create your student account."
      footer={
        <Link to="/login" className="font-medium text-navy-700 underline-offset-4 hover:underline">
          Back to login
        </Link>
      }
    >
      <NewPasswordForm
        path="/confirm-registration"
        save={confirmRegistration}
        button="Create account"
        savingText="Creating account"
        done="Account created. You can log in now."
        newLink={{ to: '/register', label: 'Register again' }}
      />
    </AuthLayout>
  )
}
