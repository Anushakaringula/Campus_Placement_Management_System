/** The same limit as the backend, checked first to save a useless upload. */
const MAX_MEGABYTES = 5

export function validateResumeFile(file) {
  if (!file) return 'Choose a PDF file'
  if (!file.name.toLowerCase().endsWith('.pdf')) return 'Choose a PDF file'
  if (file.size === 0) return 'This file is empty'
  if (file.size > MAX_MEGABYTES * 1024 * 1024) return `The file must be ${MAX_MEGABYTES} MB or smaller`
  return ''
}

export const formatFileSize = (bytes) =>
  bytes < 1024 * 1024 ? `${Math.max(1, Math.round(bytes / 1024))} KB` : `${(bytes / 1024 / 1024).toFixed(1)} MB`
