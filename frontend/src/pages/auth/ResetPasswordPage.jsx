import { Link } from 'react-router'
import { resetPassword } from '../../api/auth'
import AuthLayout from '../../layouts/AuthLayout'
import NewPasswordForm from './NewPasswordForm'

export default function ResetPasswordPage() {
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
      <NewPasswordForm
        path="/reset-password"
        save={resetPassword}
        button="Change password"
        savingText="Changing password"
        done="Password changed. Log in with your new password."
        newLink={{ to: '/forgot-password', label: 'Request a new link' }}
      />
    </AuthLayout>
  )
}
