import client from './client'

/** Standard branches as { code, name }, for forms. */
export const getBranches = async () => (await client.get('/branches')).data
