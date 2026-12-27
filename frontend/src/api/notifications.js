import client from './client'

/** Works the same for every role: the backend takes the owner from the token. `page` starts at 0. */
export const getNotifications = async (params) => (await client.get('/notifications', { params })).data

// These return the number of unread notifications.
export const countUnread = async () => (await client.get('/notifications/unread-count')).data.unread
export const markRead = async (id) => (await client.patch(`/notifications/${encodeURIComponent(id)}/read`)).data.unread

/** Leaves notifications newer than `upTo` unread, because the user has not seen them yet. */
export const markAllRead = async (upTo) =>
  (await client.patch('/notifications/read-all', null, { params: { upTo } })).data.unread
