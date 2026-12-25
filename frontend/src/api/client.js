import axios from 'axios'
import { getSession } from '../utils/session'

const client = axios.create({
  baseURL: '/api',
  timeout: 15000,
})

let onSessionExpired = () => {}

/** AuthProvider registers what should happen when the backend rejects our token. */
export function setSessionExpiredHandler(handler) {
  onSessionExpired = handler
}

client.interceptors.request.use((config) => {
  const token = getSession()?.token
  // Spring rejects a bad token even on public endpoints, so login and register opt out.
  if (token && !config.skipAuth) {
    config.headers.Authorization = `Bearer ${token}`
    config.sentToken = token
  }
  return config
})

client.interceptors.response.use(
  (response) => response,
  (error) => {
    const sentToken = error.config?.sentToken
    // A 401 only means "session expired" if we sent the token that is still in use.
    // Wrong login credentials carry no token, so they reach the login form untouched.
    if (error.response?.status === 401 && sentToken && sentToken === getSession()?.token) {
      onSessionExpired()
    }
    // A 403 keeps the session: the user is signed in but not allowed to do this.
    return Promise.reject(error)
  },
)

export default client
