import client from './client'

const orNull = (value) => value.trim() || null

const toProfile = (form) => ({
  companyName: form.companyName.trim(),
  website: orNull(form.website),
  industry: orNull(form.industry),
  location: orNull(form.location),
  contactPerson: orNull(form.contactPerson),
  contactEmail: orNull(form.contactEmail),
})

// Company: the backend finds the profile from the token.
export const getMyCompany = async () => (await client.get('/companies/me')).data

export const updateMyCompany = async (form) => (await client.put('/companies/me', toProfile(form))).data

// TPO only.
export const getAllCompanies = async () => (await client.get('/tpo/companies')).data

export const getCompany = async (id) => (await client.get(`/tpo/companies/${encodeURIComponent(id)}`)).data

export const createCompany = async (form) =>
  (
    await client.post('/tpo/companies', {
      representativeName: form.representativeName.trim(),
      email: form.email.trim(),
      password: form.password,
      ...toProfile(form),
    })
  ).data
