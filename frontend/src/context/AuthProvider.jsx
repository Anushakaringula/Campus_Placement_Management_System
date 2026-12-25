import { useCallback, useEffect, useMemo, useState } from 'react'
import toast from 'react-hot-toast'
import * as authApi from '../api/auth'
import { setSessionExpiredHandler } from '../api/client'
import { clearSession, getSession, saveSession } from '../utils/session'
import { AuthContext } from './AuthContext'

// status: 'loading' | 'authenticated' | 'anonymous' | 'unreachable'
export default function AuthProvider({ children }) {
  const [user, setUser] = useState(null)
  const [status, setStatus] = useState(() => (getSession() ? 'loading' : 'anonymous'))

  const logout = useCallback(() => {
    clearSession()
    setUser(null)
    setStatus('anonymous')
  }, [])

  useEffect(() => {
    setSessionExpiredHandler(() => {
      logout()
      toast.error('Your session has expired. Please sign in again.', { id: 'session-expired' })
    })
    return () => setSessionExpiredHandler(() => {})
  }, [logout])

  // Check a token kept from before a page refresh against the backend.
  useEffect(() => {
    if (status !== 'loading') return undefined
    let ignore = false

    authApi
      .getCurrentUser()
      .then(({ userId, email, role }) => {
        if (ignore) return
        // /auth/me does not return the name, so use the one kept at login (display only).
        setUser({ id: Number(userId), email, role, name: getSession()?.name || email })
        setStatus('authenticated')
      })
      .catch((error) => {
        // A 401 is already handled by the session-expired handler. If the server
        // is just down, keep the token and let the user retry.
        if (!ignore && error.response?.status !== 401) setStatus('unreachable')
      })

    return () => {
      ignore = true
    }
  }, [status])

  const login = useCallback(async (credentials) => {
    const { token, user: account } = await authApi.login(credentials)
    saveSession({ token, name: account.name })
    setUser(account)
    setStatus('authenticated')
    return account
  }, [])

  const retry = useCallback(() => setStatus('loading'), [])

  const value = useMemo(
    () => ({
      user,
      role: user?.role ?? null,
      status,
      isAuthenticated: status === 'authenticated',
      login,
      logout,
      retry,
    }),
    [user, status, login, logout, retry],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
