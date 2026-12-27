import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { Outlet } from 'react-router'
import * as api from '../api/notifications'
import { NotificationContext } from './NotificationContext'

const POLL_INTERVAL = 30_000

/**
 * A route wrapper for signed-in pages. It asks for the unread count every 30 seconds while the tab
 * is visible, and remembers what was read, so the bell and the history page always agree.
 */
export default function NotificationProvider() {
  const [unread, setUnread] = useState(0)
  // Grows when the count goes up. Open lists load again when it changes.
  const [arrivals, setArrivals] = useState(0)
  const [read, setRead] = useState({ ids: new Set(), upTo: 0 })
  const known = useRef(null)
  const changes = useRef(0)

  const show = useCallback((count) => {
    if (known.current !== null && count > known.current) setArrivals((n) => n + 1)
    known.current = count
    setUnread(count)
  }, [])

  const refresh = useCallback(async () => {
    const before = changes.current
    try {
      const count = await api.countUnread()
      // Something was marked as read in the meantime, so this answer may be too old.
      if (before === changes.current) show(count)
    } catch {
      // Keep the last count. The next poll tries again.
    }
  }, [show])

  useEffect(() => {
    const refreshIfVisible = () => {
      if (!document.hidden) refresh()
    }
    refreshIfVisible()
    const timer = setInterval(refreshIfVisible, POLL_INTERVAL)
    document.addEventListener('visibilitychange', refreshIfVisible)
    return () => {
      clearInterval(timer)
      document.removeEventListener('visibilitychange', refreshIfVisible)
    }
  }, [refresh])

  const change = useCallback(
    async (request) => {
      changes.current++
      try {
        show(await request())
      } finally {
        changes.current++
      }
    },
    [show],
  )

  const markRead = useCallback(
    async (id) => {
      await change(() => api.markRead(id))
      setRead((current) => ({ ...current, ids: new Set(current.ids).add(id) }))
    },
    [change],
  )

  /** `newestSeen` is the id of the newest notification on the screen, if the screen shows the newest ones. */
  const markAllRead = useCallback(
    async (newestSeen) => {
      const upTo = newestSeen ?? (await api.getNotifications({ size: 1 })).items[0]?.id
      if (!upTo) return
      await change(() => api.markAllRead(upTo))
      setRead((current) => ({ ...current, upTo: Math.max(current.upTo, upTo) }))
    },
    [change],
  )

  const value = useMemo(
    () => ({
      unread,
      arrivals,
      markRead,
      markAllRead,
      isRead: (notification) => notification.read || notification.id <= read.upTo || read.ids.has(notification.id),
    }),
    [unread, arrivals, read, markRead, markAllRead],
  )

  return (
    <NotificationContext.Provider value={value}>
      <Outlet />
    </NotificationContext.Provider>
  )
}
