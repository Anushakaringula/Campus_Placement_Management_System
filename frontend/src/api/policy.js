import client from './client'

// TPO: the one placement policy. A save sends the version that the page showed.
export const getPolicy = async () => (await client.get('/tpo/placement-policy')).data
export const updatePolicy = async (policy) => (await client.put('/tpo/placement-policy', policy)).data

// Student: the policy, the own selections and offers, and what both mean together.
export const getMyPolicy = async () => (await client.get('/students/me/placement-policy')).data
