import toast from 'react-hot-toast'
import { Check } from 'lucide-react'
import { Link } from 'react-router'
import { useNotifications } from '../hooks/useNotifications'
import { getErrorMessage } from '../utils/errors'
import { formatDateTime } from '../utils/format'

/** Used by the bell and by the history page. Opening a notification also marks it as read. */
export default function NotificationList({ items, onOpen }) {
  const { isRead, markRead } = useNotifications()

  const open = (notification) => {
    // Not awaited: the page opens at once. If this fails, the notification only stays unread.
    if (!isRead(notification)) markRead(notification.id).catch(() => {})
    onOpen?.(notification)
  }

  return (
    <ul className="divide-y divide-slate-200">
      {items.map((notification) => {
        const read = isRead(notification)
        return (
          <li key={notification.id} className={`flex items-start gap-2 pr-3 ${read ? '' : 'bg-navy-50'}`}>
            <Link
              to={notification.link}
              onClick={() => open(notification)}
              className="flex min-w-0 flex-1 gap-3 py-3 pl-4 hover:underline focus-visible:-outline-offset-2"
            >
              <span
                aria-hidden="true"
                className={`mt-1.5 size-2 shrink-0 rounded-full ${read ? 'bg-transparent' : 'bg-navy-600'}`}
              />
              <span className="min-w-0">
                <span className={`block text-sm break-words text-slate-900 ${read ? '' : 'font-semibold'}`}>
                  {!read && <span className="sr-only">Unread: </span>}
                  {notification.title}
                </span>
                <span className="mt-0.5 block text-sm break-words text-slate-600">{notification.message}</span>
                <time dateTime={`${notification.createdAt}+05:30`} className="mt-1 block text-xs text-slate-500">
                  {formatDateTime(notification.createdAt)}
                </time>
              </span>
            </Link>
            {!read && (
              <button
                type="button"
                onClick={() => markRead(notification.id).catch((error) => toast.error(getErrorMessage(error)))}
                aria-label={`Mark as read: ${notification.title}`}
                title="Mark as read"
                className="mt-2 rounded-md p-1.5 text-slate-500 hover:bg-white hover:text-slate-900"
              >
                <Check className="size-4" aria-hidden="true" />
              </button>
            )}
          </li>
        )
      })}
    </ul>
  )
}
