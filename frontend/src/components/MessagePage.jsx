import { Link } from 'react-router'
import { useAuth } from '../hooks/useAuth'
import { useTitle } from '../hooks/useTitle'
import { homePathFor } from '../utils/roles'
import { buttonClass } from './buttonStyles'

export default function MessagePage({ title, description }) {
  const { role } = useAuth()
  useTitle(title)

  return (
    <main className="flex min-h-dvh items-center justify-center px-4">
      <div className="max-w-md text-center">
        <h1 className="text-xl font-semibold text-slate-900">{title}</h1>
        <p className="mt-2 text-sm text-slate-600">{description}</p>
        <Link to={homePathFor(role)} className={buttonClass('primary', 'mt-6')}>
          {role ? 'Go to your dashboard' : 'Go to home page'}
        </Link>
      </div>
    </main>
  )
}
