import { useEffect } from 'react'

const SITE = 'Campus Placement'

/** Names the browser tab, so tabs, bookmarks and the history can be told apart. */
export function useTitle(title) {
  useEffect(() => {
    document.title = title ? `${title} | ${SITE}` : `${SITE} Management System`
  }, [title])
}
