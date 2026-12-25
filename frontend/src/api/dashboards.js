import client from './client'

export const getStudentDashboard = async () => (await client.get('/students/me/dashboard')).data
export const getCompanyDashboard = async () => (await client.get('/company/dashboard')).data
export const getTpoDashboard = async () => (await client.get('/tpo/dashboard')).data
