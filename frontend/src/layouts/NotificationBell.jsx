import { useCallback } from 'react'
import { Bell, BellOff } from 'lucide-react'
import { getNotifications } from '../api/notifications'
import AsyncContent from '../components/AsyncContent'
import EmptyState from '../components/EmptyState'
import MarkAllReadButton from '../components/MarkAllReadButton'
import NotificationList from '../components/NotificationList'
import TextLink from '../components/TextLink'
import { useFetch } from '../hooks/useFetch'
import { useNotifications } from '../hooks/useNotifications'
import { usePopover } from '../hooks/usePopover'

const RECENT = 6

/** Only exists while it is open, so the list is loaded when it is needed and is always fresh. */
function RecentNotifications({ onOpen, onClose }) {
  const { arrivals } = useNotifications()
  // `arrivals` is not used inside: a new value makes a new function, which loads the list again.
  // eslint-disable-next-line react-hooks/exhaustive-deps
  const request = useFetch(useCallback(() => getNotifications({ size: RECENT }), [arrivals]))

  return (
    <section
      id="recent-notifications"
      aria-label="Recent notifications"
      className="fixed inset-x-3 top-16 z-20 flex max-h-[calc(100dvh-5rem)] flex-col rounded-lg border border-slate-200 bg-white shadow-lg sm:absolute sm:inset-x-auto sm:top-full sm:right-0 sm:mt-2 sm:w-96"
    >
      <div className="flex items-center justify-between gap-3 border-b border-slate-200 px-4 py-2.5">
        <h2 className="text-sm font-semibold text-slate-900">Notifications</h2>
        <MarkAllReadButton newestSeen={request.data?.items[0]?.id} className="px-2.5 py-1.5 text-xs" />
      </div>
      <div className="overflow-y-auto">
        <AsyncContent request={request} label="Loading notifications">
          {({ items }) =>
            items.length > 0 ? (
              <NotificationList items={items} onOpen={onOpen} />
            ) : (
              <EmptyState icon={BellOff} title="No notifications yet" />
            )
          }
        </AsyncContent>
      </div>
      <div className="border-t border-slate-200 px-4 py-3 text-center text-sm">
        <TextLink to="/notifications" onClick={onClose}>
          View all notifications
        </TextLink>
      </div>
    </section>
  )
}

export default function NotificationBell({ onOpen }) {
  const { unread } = useNotifications()
  const { open, containerRef, buttonRef, close, toggle } = usePopover()

  return (
    <div ref={containerRef} className="ml-auto sm:relative">
      <button
        ref={buttonRef}
        type="button"
        onClick={toggle}
        aria-expanded={open}
        aria-controls={open ? 'recent-notifications' : undefined}
        aria-label={unread > 0 ? `Notifications, ${unread} unread` : 'Notifications'}
        className="relative rounded-md p-2 text-slate-600 hover:bg-slate-100"
      >
        <Bell className="size-5" aria-hidden="true" />
        {unread > 0 && (
          <span
            aria-hidden="true"
            className="absolute -top-0.5 -right-0.5 min-w-5 rounded-full bg-red-600 px-1 text-center text-xs leading-5 font-semibold text-white tabular-nums"
          >
            {unread > 99 ? '99+' : unread}
          </span>
        )}
      </button>
      {open && (
        <RecentNotifications
          onClose={close}
          onOpen={(notification) => {
            close()
            onOpen(notification)
          }}
        />
      )}
    </div>
  )
}
