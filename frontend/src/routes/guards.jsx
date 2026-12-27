import { Navigate, Outlet, useLocation } from 'react-router'
import ErrorState from '../components/ErrorState'
import PageLoader from '../components/PageLoader'
import { useAuth } from '../hooks/useAuth'
import { homePathFor } from '../utils/roles'

/*
 * These guards only decide what the browser shows. The backend checks the
 * token and role on every request, and that is the real security boundary.
 */
export function ProtectedRoute() {
  const { status, retry } = useAuth()
  const location = useLocation()

  if (status === 'loading') return <PageLoader fullScreen />
  if (status === 'unreachable') {
    return (
      <div className="mx-auto max-w-lg px-4 py-24">
        <ErrorState message="The server is unavailable, so we could not restore your session." onRetry={retry} />
      </div>
    )
  }
  if (status !== 'authenticated') {
    return <Navigate to="/login" replace state={{ from: location.pathname }} />
  }
  return <Outlet />
}

export function RoleRoute({ role: requiredRole }) {
  const { role } = useAuth()
  return role === requiredRole ? <Outlet /> : <Navigate to="/unauthorized" replace />
}

/** Login and registration are skipped by users who are already signed in. */
export function GuestRoute() {
  const { status, role } = useAuth()
  const from = useLocation().state?.from

  if (status === 'loading') return <PageLoader fullScreen />
  if (status === 'authenticated') {
    const home = homePathFor(role)
    // Return to the page they wanted, but only if it is for every role or inside their own role's area.
    const area = `/${home.split('/')[1]}/`
    return <Navigate to={from === '/notifications' || from?.startsWith(area) ? from : home} replace />
  }
  return <Outlet />
}
