// Offers: a company releases and revokes them, students answer, a worker expires them, the TPO tracks them.
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { after, before, test } from 'node:test'
import { launch } from './browser.mjs'

let app, tpo, wayne, jobId
const students = {}
const applications = {}
const NAMES = ['Arun Accept', 'Divya Decline', 'Esha Expire']
const TERMS = {
  employmentType: 'INTERNSHIP_THEN_FULL_TIME',
  joiningDate: '2099-07-01',
  acceptanceDeadline: '2099-03-01T17:30',
  additionalInstructions: 'Bring your original certificates',
}

before(async () => {
  app = await launch()
  ;[tpo, wayne] = await Promise.all([app.newUser(), app.newUser()])
  for (const name of NAMES) students[name] = await app.newUser()
})
after(() => app.close())

const sql = (statement) =>
  execFileSync('psql', [
    ...['-h', '127.0.0.1', '-p', process.env.E2E_DB_PORT, '-U', 'placement_user', '-d', 'campus_placement'],
    ...['-v', 'ON_ERROR_STOP=1', '-c', statement],
  ])

const release = async (name, values = {}) => {
  await wayne.open(`/company/applications/${applications[name]}/offers/new`)
  await wayne.fill({ ...TERMS, ...values })
  await wayne.submit()
  await wayne.sees('Offer released')
  await wayne.sees(`Offer for ${name}`)
  return new URL(wayne.page.url()).pathname.split('/').pop()
}

const stat = (user, label) =>
  user.page.evaluate(
    (l) => Number([...document.querySelectorAll('dt')].find((dt) => dt.innerText === l).nextElementSibling.innerText),
    label,
  )

test('a company selects three students', async () => {
  await tpo.login('tpo@example.com')
  await tpo.isAt('/tpo/dashboard')
  await tpo.open('/tpo/companies/new')
  await tpo.fill({ representativeName: 'Rep', email: 'offers.company@example.com', password: 'password123', companyName: 'Offerwell Labs' })
  await tpo.submit()
  await tpo.sees('Company account created')

  await wayne.login('offers.company@example.com')
  await wayne.isAt('/company/dashboard')
  await wayne.open('/company/offers')
  await wayne.sees('No offers yet')
  await wayne.open('/company/jobs/new')
  await wayne.fill({
    title: 'Security Engineer',
    description: 'Protect systems',
    location: 'Pune',
    salary: '1500000',
    vacancies: '5',
    applicationDeadline: '2099-01-31',
  })
  await wayne.submit()
  await wayne.sees('Draft saved')
  await wayne.click('Publish')
  await wayne.click('Publish job')
  await wayne.sees('Job published')
  jobId = new URL(wayne.page.url()).pathname.split('/').pop()

  for (const [index, name] of NAMES.entries()) {
    const user = students[name]
    const email = `offer${index}@example.com`
    await user.register(name, email)
    await user.login(email)
    await user.isAt('/student/dashboard')
    await user.open('/student/profile')
    await user.fill({ rollNumber: `OFFER0${index}`, branch: 'CSE', graduationYear: '2027', cgpa: '9' })
    await user.submit()
    await user.sees('Profile created')
    await tpo.open('/tpo/students')
    await tpo.click(name)
    await tpo.click('Verify')
    await tpo.click('Verify profile')
    await tpo.sees('Profile verified')
    await user.open(`/student/jobs/${jobId}`)
    await user.click('Apply')
    await user.click('Submit application')
    await user.sees('Application submitted')
    await user.open('/student/offers')
    await user.sees('No offers waiting for you')

    await wayne.open(`/company/jobs/${jobId}/applicants`)
    await wayne.click(`Shortlist ${name}`)
    await wayne.click('Shortlist applicant')
    await wayne.sees('Applicant shortlisted')
    await wayne.click(`Select ${name}`)
    await wayne.click('Select applicant')
    await wayne.sees('Applicant selected')
    const link = await wayne.page.waitForSelector(`a[aria-label="Release offer to ${name}"]`)
    applications[name] = await link.evaluate((a) => a.getAttribute('href').split('/')[3])
  }
})

test('company releases an offer with checked terms', async () => {
  await wayne.click('Release offer to Arun Accept')
  await wayne.sees('Annual compensation')
  await wayne.sees('0 of 5 places used')
  // The job suggests the first values.
  assert.equal(await wayne.page.$eval('input[name=jobTitle]', (input) => input.value), 'Security Engineer')
  assert.equal(await wayne.page.$eval('input[name=annualCompensation]', (input) => Number(input.value)), 1500000)
  await wayne.submit()
  await wayne.sees('Choose an employment type')
  await wayne.sees('Acceptance deadline is required')
  await wayne.fill({ ...TERMS, joiningDate: '2099-02-01' })
  await wayne.submit()
  await wayne.sees('The joining date cannot be before the acceptance deadline')
  // Only the server knows the time.
  await wayne.fill({ joiningDate: '2099-07-01', acceptanceDeadline: '2020-01-01T10:00' })
  await wayne.submit()
  await wayne.page.waitForSelector('input[name=acceptanceDeadline][aria-invalid=true]')
  await wayne.screenshot('offer-form')

  await release('Arun Accept')
  await wayne.sees('Bring your original certificates')
  await wayne.screenshot('offer-company')

  // A second active offer is not possible, also not through the address.
  await wayne.open(`/company/applications/${applications['Arun Accept']}/offers/new`)
  await wayne.isAt(`/company/applications/${applications['Arun Accept']}`)
  await wayne.sees('Pending')
  await wayne.screenshot('offer-applicant')
  await wayne.open(`/company/jobs/${jobId}/applicants`)
  await wayne.sees('Offer pending')
  const cutOff = await wayne.page.$eval('[aria-label="Applicants table"]', (table) => table.scrollWidth > table.clientWidth)
  assert.equal(cutOff, false, 'the table does not fit on a laptop screen')
  await wayne.screenshot('offer-applicants')
})

test('no more offers than vacancies', async () => {
  const change = async (number) => {
    await wayne.open(`/company/jobs/${jobId}`)
    await wayne.click('Change vacancies')
    await wayne.sees('use 1 now')
    await wayne.fill({ vacancies: number })
    await wayne.click('Save vacancies')
  }
  await change('0')
  await wayne.sees('Enter a whole number from 1 to 10,000')
  await wayne.screenshot('vacancies-dialog')
  await change('1')
  await wayne.sees('Vacancies saved')
  await wayne.open(`/company/applications/${applications['Divya Decline']}/offers/new`)
  await wayne.sees('All places of this job are used: 1 of 1')
  await wayne.screenshot('vacancies-full')
  await wayne.click('Open the job to change its vacancies')
  await wayne.isAt(`/company/jobs/${jobId}`)
  await change('5')
  await wayne.sees('Vacancies saved')
})

test('student accepts an offer', async () => {
  const arun = students['Arun Accept']
  await arun.open('/student/dashboard')
  await arun.sees('Waiting for your answer')
  assert.equal(await stat(arun, 'Waiting for your answer'), 1)
  await arun.open('/notifications')
  await arun.sees('You have an offer: Security Engineer')
  await arun.open('/student/offers')
  await arun.sees('Answer before')
  await arun.screenshot('offers-student')
  await arun.click('Security Engineer, Offerwell Labs')
  await arun.sees('Internship, then full time')
  await arun.sees('Bring your original certificates')
  await arun.screenshot('offer-student')
  await arun.click('Accept offer')
  await arun.sees('You cannot take this back')
  await arun.screenshot('offer-accept')
  await arun.click('Accept this offer')
  await arun.sees('Offer accepted')
  await arun.sees('Accepted on')
  assert.equal(await arun.hasButton('Decline'), false)

  // An accepted offer is final for the company too.
  await wayne.open('/company/offers')
  await wayne.click('Arun Accept')
  await wayne.sees('Accepted on')
  assert.equal(await wayne.hasButton('Revoke offer'), false)
})

test('student declines with a reason, and the company releases a better offer', async () => {
  const divya = students['Divya Decline']
  const first = await release('Divya Decline')
  await divya.open(`/student/offers/${first}`)
  await divya.click('Decline')
  await divya.fill({ reason: 'The location is too far' })
  await divya.click('Decline this offer')
  await divya.sees('Offer declined')
  await divya.sees('The location is too far')

  await wayne.open('/notifications')
  await wayne.sees('Offer declined: Security Engineer')
  await release('Divya Decline', { workLocation: 'Remote' })
  await wayne.click('View applicant and all offers')
  await wayne.sees('Declined')
  await wayne.sees('Pending')
  await wayne.screenshot('offer-history')
})

test('company revokes an offer while the student has it open', async () => {
  const divya = students['Divya Decline']
  await divya.open('/student/offers')
  await divya.click('Security Engineer, Offerwell Labs')
  await divya.sees('Remote')
  await divya.sees('Accept offer')

  await wayne.open('/company/offers')
  await wayne.filter('Filter by status', 'RELEASED')
  await wayne.sees('1 of 3 shown')
  await wayne.click('Divya Decline')
  await wayne.click('Revoke offer')
  await wayne.click('Revoke this offer')
  await wayne.sees('Enter a reason')
  await wayne.fill({ reason: 'The position was closed' })
  await wayne.screenshot('offer-revoke')
  await wayne.click('Revoke this offer')
  await wayne.sees('Offer revoked')
  await wayne.sees('The position was closed')

  // The old page still has the button. The server refuses, and the page shows the present state.
  await divya.click('Accept offer')
  await divya.click('Accept this offer')
  await divya.sees('The position was closed')
  await divya.sees('Revoked on')
  assert.equal(await divya.hasButton('Accept offer'), false)
})

test('an unanswered offer expires by itself', async () => {
  const esha = students['Esha Expire']
  const id = await release('Esha Expire')
  await esha.open(`/student/offers/${id}`)
  await esha.sees('Accept offer')
  sql(`UPDATE offers SET released_at = released_at - interval '2 days',
         acceptance_deadline = date_trunc('minute', now() AT TIME ZONE 'Asia/Kolkata') - interval '1 minute' WHERE id = ${id}`)
  await esha.click('Accept offer')
  await esha.click('Accept this offer')
  await esha.sees('Expired')
  assert.equal(await esha.hasButton('Accept offer'), false)
  await esha.screenshot('offer-expired')

  // The worker runs every second here and tells both sides.
  for (let attempt = 0; ; attempt++) {
    await wayne.open('/notifications')
    await wayne.sees('Offer declined')
    if (await wayne.page.evaluate(() => document.body.innerText.includes('Offer expired: Security Engineer'))) break
    assert.ok(attempt < 20, 'the worker did not expire the offer')
    await new Promise((resolve) => setTimeout(resolve, 500))
  }
  await esha.open('/notifications')
  await esha.sees('Offer expired: Security Engineer')
})

test('TPO counts offers and students separately, and filters', async () => {
  await tpo.open('/tpo/offers')
  await tpo.sees('4 of 4 shown')
  await tpo.sees('Total offers')
  assert.equal(await stat(tpo, 'Total offers'), 4)
  for (const label of ['Accepted', 'Declined', 'Expired', 'Revoked']) assert.equal(await stat(tpo, label), 1, label)
  assert.equal(await stat(tpo, 'Pending'), 0)
  assert.equal(await stat(tpo, 'Accepted an offer'), 1)
  assert.equal(await stat(tpo, 'Selected, nothing accepted yet'), (await stat(tpo, 'Selected')) - 1)
  await tpo.screenshot('offers-tpo')

  await tpo.filter('Filter by status', 'REVOKED')
  await tpo.sees('1 of 1 shown')
  await tpo.filter('Filter by branch', 'CIVIL')
  await tpo.sees('No matching offers')
  await tpo.click('Clear filters')
  await tpo.sees('4 of 4 shown')
  await tpo.search('divya')
  await tpo.sees('2 of 2 shown')
  await tpo.search('Arun')
  await tpo.sees('1 of 1 shown')
  await tpo.click('Arun Accept')
  await tpo.sees('Accepted on')
  for (const action of ['Accept offer', 'Decline', 'Revoke offer']) assert.equal(await tpo.hasButton(action), false)
  await tpo.screenshot('offer-tpo')
  await tpo.click('Back to offers')
  await tpo.sees('1 of 1 shown')

  await tpo.open('/tpo/applications')
  await tpo.sees('Revoked')
  await tpo.screenshot('offer-tracking')
  await tpo.open('/tpo/dashboard')
  await tpo.sees('Students who accepted')
  await tpo.screenshot('offer-tpo-dashboard')
})

test('the audit log names the system for an expired offer', async () => {
  await tpo.open('/tpo/audit-logs?resourceType=OFFER')
  await tpo.sees('8 of 8 shown')
  await tpo.sees('Automatic')
  await tpo.screenshot('offer-audit')
  await tpo.open('/tpo/audit-logs?action=OFFER_RELEASED')
  await tpo.click('Offer released')
  await tpo.sees('Annual compensation')
  await tpo.sees('Internship, then full time')
})

test('pages work on a phone, and nobody opens the pages of another role', async () => {
  const arun = students['Arun Accept']
  const link = await (async () => {
    await arun.open('/student/offers')
    return (await arun.page.waitForSelector('a[href^="/student/offers/"]')).evaluate((a) => a.getAttribute('href'))
  })()
  for (const path of ['/student/offers', link]) assert.equal(await arun.overflowsOnMobile(path), false, path)
  for (const path of ['/company/offers', `/company/applications/${applications['Divya Decline']}/offers/new`]) {
    assert.equal(await wayne.overflowsOnMobile(path), false, path)
  }
  assert.equal(await tpo.overflowsOnMobile('/tpo/offers'), false)

  await students['Esha Expire'].open(link)
  await students['Esha Expire'].sees('not found')
  await arun.open('/tpo/offers')
  await arun.doesNotSee('Total offers')
  await arun.open('/company/offers')
  await arun.doesNotSee('To release an offer')
})

test('no page logged an error', () => assert.deepEqual(app.problems, []))
