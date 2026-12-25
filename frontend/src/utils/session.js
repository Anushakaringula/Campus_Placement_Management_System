/*
 * Holds the current session. The in-memory copy is what the app reads;
 * sessionStorage only lets a page refresh keep the user signed in.
 *
 * Trade-off: any script running on this page (XSS) can read sessionStorage.
 * It is cleared when the tab closes and is not shared between tabs, and the
 * token expires after one hour. See README.md.
 */
const STORAGE_KEY = 'cpms.session'

function readStored() {
  try {
    const stored = JSON.parse(sessionStorage.getItem(STORAGE_KEY))
    return stored?.token ? stored : null
  } catch {
    return null
  }
}

let current = readStored()

export const getSession = () => current

export function saveSession({ token, name }) {
  current = { token, name }
  try {
    sessionStorage.setItem(STORAGE_KEY, JSON.stringify(current))
  } catch {
    // Storage can be blocked by the browser; the in-memory session still works.
  }
}

export function clearSession() {
  current = null
  try {
    sessionStorage.removeItem(STORAGE_KEY)
  } catch {
    // Nothing was stored.
  }
}
