import client from './client'
import { FILE_TIMEOUT, getFile } from './files'

const mine = '/students/me/resumes'
const one = (id) => `${mine}/${encodeURIComponent(id)}`

// The student's own resumes.
export const getMyResumes = async () => (await client.get(mine)).data
export const setDefaultResume = async (id) => (await client.patch(`${one(id)}/default`)).data
export const deleteResume = async (id) => client.delete(one(id))

/** onProgress receives whole percentages of the bytes sent. */
export async function uploadResume({ file, makeDefault }, onProgress) {
  const form = new FormData()
  form.append('file', file)
  form.append('makeDefault', String(makeDefault))
  const { data } = await client.post(mine, form, {
    timeout: FILE_TIMEOUT,
    onUploadProgress: ({ loaded, total }) => total && onProgress(Math.round((loaded / total) * 100)),
  })
  return data
}

// Paths for getResumeFile. Companies and the TPO reach a resume only through an application.
export const myResumePath = (id) => `${one(id)}/file`
export const companyResumePath = (applicationId) => `/company/applications/${encodeURIComponent(applicationId)}/resume`
export const tpoResumePath = (applicationId) => `/tpo/applications/${encodeURIComponent(applicationId)}/resume`

/** Always as a PDF, so the browser can never open it as a web page of this site. */
export const getResumeFile = (path) => getFile(path, 'application/pdf')
