import client from './client'
import { FILE_TIMEOUT, getCsv, postForCsv } from './files'

/** The two imports have the same requests under different addresses. */
export const STUDENT_IMPORT = '/tpo/student-imports'
export const roundImport = (jobId, roundId) =>
  `/company/jobs/${encodeURIComponent(jobId)}/rounds/${encodeURIComponent(roundId)}/results-import`

function formWith(file, fields = {}) {
  const form = new FormData()
  form.append('file', file)
  Object.entries(fields).forEach(([name, value]) => form.append(name, value))
  return form
}

export const getImportTemplate = (path) => getCsv(`${path}/template`)
/** Saves nothing. */
export const previewImport = async (path, file) =>
  (await client.post(`${path}/preview`, formWith(file), { timeout: FILE_TIMEOUT })).data
export const getImportProblems = (path, file) => postForCsv(`${path}/problems`, formWith(file))
/** The file is sent again and checked again. The fingerprint is the one of the preview that the user saw. */
export const confirmImport = async (path, file, fingerprint) =>
  (await client.post(path, formWith(file, { fingerprint }), { timeout: FILE_TIMEOUT })).data
