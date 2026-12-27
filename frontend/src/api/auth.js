import client from './client'

/** Returns { token, tokenType, user: { id, name, email, role, createdAt } } */
export const login = async ({ email, password }) =>
  (await client.post('/auth/login', { email: email.trim(), password }, { skipAuth: true })).data

/** Only sends an email with a link. Returns { message }, which is the same whether or not the account exists. */
export const register = async ({ name, email }) =>
  (await client.post('/auth/register', { name: name.trim(), email: email.trim() }, { skipAuth: true })).data

/** Creates the account, always for a student. */
export const confirmRegistration = async ({ token, password }) =>
  (await client.post('/auth/register/confirm', { token, password }, { skipAuth: true })).data

/** Returns { message }, which is the same whether or not the account exists. */
export const requestPasswordReset = async ({ email }) =>
  (await client.post('/auth/forgot-password', { email: email.trim() }, { skipAuth: true })).data

export const resetPassword = async ({ token, password }) =>
  (await client.post('/auth/reset-password', { token, password }, { skipAuth: true })).data

/** Returns { userId, email, role }. It does not include the name. */
export const getCurrentUser = async () => (await client.get('/auth/me')).data
