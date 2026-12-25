import { getErrorMessage } from '../utils/errors'
import ErrorState from './ErrorState'
import PageLoader from './PageLoader'

/** Renders the loading and error states of a useFetch() result, then children(data). */
export default function AsyncContent({ request, label, children }) {
  if (request.status === 'loading') return <PageLoader label={label} />
  if (request.status === 'error') {
    return <ErrorState message={getErrorMessage(request.error)} onRetry={request.reload} />
  }
  return children(request.data)
}
