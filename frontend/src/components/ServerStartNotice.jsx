import { useEffect, useState } from 'react'
import client, { API } from '../api/client'

const SLOW_AFTER = 4000

/**
 * A server on a free plan sleeps when nobody uses it. This asks it to start as soon as somebody opens the
 * website, and explains the wait if there is one.
 */
export default function ServerStartNotice() {
  const [waiting, setWaiting] = useState(false)

  useEffect(() => {
    if (!API) return
    const timer = setTimeout(() => setWaiting(true), SLOW_AFTER)
    client
      .get('/health', { skipAuth: true })
      // The page's own requests show what is wrong.
      .catch(() => {})
      .finally(() => {
        clearTimeout(timer)
        setWaiting(false)
      })
    return () => clearTimeout(timer)
  }, [])

  return (
    <div role="status" className="fixed inset-x-0 bottom-4 z-50 px-4 empty:hidden">
      {waiting && (
        <p className="mx-auto w-fit rounded-lg bg-navy-900 px-4 py-3 text-sm text-white shadow-lg">
          The server is starting after a quiet time. This can take a minute or two.
        </p>
      )}
    </div>
  )
}
