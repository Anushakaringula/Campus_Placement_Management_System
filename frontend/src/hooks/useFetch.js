import { useCallback, useEffect, useState } from 'react'

/**
 * Loads data when the component mounts.
 * `fetcher` must be a stable function, such as one exported from src/api.
 */
export function useFetch(fetcher) {
  const [state, setState] = useState({ status: 'loading', data: null, error: null })
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    let ignore = false
    fetcher().then(
      (data) => !ignore && setState({ status: 'success', data, error: null }),
      (error) => !ignore && setState({ status: 'error', data: null, error }),
    )
    return () => {
      ignore = true
    }
  }, [fetcher, attempt])

  const reload = useCallback(() => {
    setState({ status: 'loading', data: null, error: null })
    setAttempt((n) => n + 1)
  }, [])

  const setData = useCallback((data) => setState({ status: 'success', data, error: null }), [])

  return { ...state, reload, setData }
}
