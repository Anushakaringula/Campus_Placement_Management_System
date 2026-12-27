import client from './client'

// Files take longer than other requests on a slow connection.
export const FILE_TIMEOUT = 120_000

/** A plain link cannot send the login token, so files are loaded here. The type is chosen by us, never by the file. */
export const getFile = (path, type, params) => loadFile({ url: path, params }, type)

export const getCsv = (path, params) => getFile(path, 'text/csv', params)

/** Sends a form and receives a CSV file. */
export const postForCsv = (path, form) => loadFile({ url: path, method: 'post', data: form }, 'text/csv')

async function loadFile(request, type) {
  try {
    const { data } = await client.request({ ...request, responseType: 'blob', timeout: FILE_TIMEOUT })
    return new Blob([data], { type })
  } catch (error) {
    // With responseType "blob" an error message arrives as a file too.
    if (error.response?.data instanceof Blob) {
      error.response.data = await error.response.data
        .text()
        .then(JSON.parse)
        .catch(() => null)
    }
    throw error
  }
}
