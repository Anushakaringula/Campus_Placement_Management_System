/** Turns an Axios error into a message that is safe to show to the user. */
export function getErrorMessage(error) {
  const status = error?.response?.status
  const message = error?.response?.data?.message

  if (!error?.response) return 'Cannot reach the server. Check your connection and try again.'
  // The Vite proxy also answers with a 5xx when the backend is not running.
  if (status >= 500) {
    // Only an unexpected error of the backend has an id. It leads to the log lines of this request.
    const id = error.response.data?.requestId
    return `The server is unavailable right now. Please try again shortly.${id ? ` Reference: ${id}` : ''}`
  }
  if (message) return message
  if (status === 401) return 'Your session is no longer valid. Please sign in again.'
  if (status === 403) return 'You do not have permission to do this.'
  if (status === 400) return 'Some details are invalid. Please check the form.'
  return 'Something went wrong. Please try again.'
}

/** Field-level messages from the backend's validation response, if any. */
export const getFieldErrors = (error) => error?.response?.data?.errors ?? {}
