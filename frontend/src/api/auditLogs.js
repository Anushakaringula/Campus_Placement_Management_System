import client from './client'

/** TPO only. `filters` can contain empty values, which are not sent. `page` starts at 0. */
export const searchAuditLogs = async (filters) => {
  const params = Object.fromEntries(Object.entries(filters).filter(([, value]) => value !== '' && value != null))
  return (await client.get('/tpo/audit-logs', { params })).data
}
export const getAuditLog = async (id) => (await client.get(`/tpo/audit-logs/${encodeURIComponent(id)}`)).data
