import { useCallback } from 'react'
import { getCalendar } from '../api/calendar'
import { useFetch } from './useFetch'

/** The entries from one day to another, both included. Loads again when any of the values changes. */
export function useCalendar(role, from, to, companyId) {
  return useFetch(useCallback(() => getCalendar(role, { from, to, companyId }), [role, from, to, companyId]))
}
