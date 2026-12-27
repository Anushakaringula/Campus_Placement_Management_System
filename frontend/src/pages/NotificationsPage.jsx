import { useCallback } from 'react'
import { BellOff } from 'lucide-react'
import { useSearchParams } from 'react-router'
import { getNotifications } from '../api/notifications'
import AsyncContent from '../components/AsyncContent'
import EmptyState from '../components/EmptyState'
import MarkAllReadButton from '../components/MarkAllReadButton'
import NotificationList from '../components/NotificationList'
import PageHeader from '../components/PageHeader'
import Pagination from '../components/Pagination'
import SelectFilter from '../components/SelectFilter'
import { useFetch } from '../hooks/useFetch'
import { useNotifications } from '../hooks/useNotifications'

/** The full history, for every role. The filter and the page are in the address. */
export default function NotificationsPage() {
  const [params, setParams] = useSearchParams()
  const { arrivals } = useNotifications()
  const onlyUnread = params.get('show') === 'unread'
  const page = Math.max(0, Math.trunc(Number(params.get('page'))) || 0)

  const request = useFetch(
    useCallback(
      () => getNotifications({ unread: onlyUnread, page }),
      // A new notification loads the list again.
      // eslint-disable-next-line react-hooks/exhaustive-deps
      [onlyUnread, page, arrivals],
    ),
  )

  const update = (show, nextPage) =>
    setParams({ ...(show && { show }), ...(nextPage > 0 && { page: String(nextPage) }) }, { replace: true })

  return (
    <>
      <PageHeader
        title="Notifications"
        description="Everything that happened to your records, newest first."
        action={<MarkAllReadButton newestSeen={page === 0 ? request.data?.items[0]?.id : undefined} />}
      />
      <div className="rounded-lg border border-slate-200 bg-white shadow-xs">
        <div className="flex flex-wrap items-center gap-3 border-b border-slate-200 p-4">
          <SelectFilter
            label="Show notifications"
            allLabel="All notifications"
            options={[['unread', 'Unread only']]}
            value={onlyUnread ? 'unread' : ''}
            onChange={(show) => update(show, 0)}
          />
          <p role="status" className="ml-auto text-sm text-slate-500 tabular-nums">
            {request.data?.items.length ?? 0} of {request.data?.totalItems ?? 0} shown
          </p>
        </div>
        <AsyncContent request={request} label="Loading notifications">
          {({ items, totalPages }) => (
            <>
              {items.length > 0 ? (
                <NotificationList items={items} />
              ) : (
                <EmptyState
                  icon={BellOff}
                  title={onlyUnread ? 'No unread notifications' : 'No notifications'}
                  description={onlyUnread ? 'You have read everything.' : 'News about your records appears here.'}
                />
              )}
              <Pagination
                page={page}
                totalPages={totalPages}
                onChange={(next) => update(onlyUnread && 'unread', next)}
              />
            </>
          )}
        </AsyncContent>
      </div>
    </>
  )
}
