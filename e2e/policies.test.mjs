// Placement policies: the TPO changes the rules, and students see at once what they mean.
import assert from 'node:assert/strict'
import { after, before, test } from 'node:test'
import { launch } from './browser.mjs'

let app, tpo, officer, umbrella, pia, quinn
const jobs = {}
const applications = {}
const offers = {}
const POLICY = '/tpo/placement-policy'
const DEFAULTS = {
  placementStartsAt: 'SELECTION',
  placedStudents: 'NO_JOBS',
  maximumAcceptedOffers: '',
  verificationRequired: 'true',
}

before(async () => {
  app = await launch()
  ;[tpo, officer, umbrella, pia, quinn] = await Promise.all(Array.from({ length: 5 }, () => app.newUser()))
})
after(() => app.close())

const publishJob = async (title, salary) => {
  await umbrella.open('/company/jobs/new')
  await umbrella.fill({ title, description: 'Work', location: 'Pune', salary: String(salary), vacancies: '5', applicationDeadline: '2099-01-31' })
  await umbrella.submit()
  await umbrella.sees('Draft saved')
  await umbrella.click('Publish')
  await umbrella.click('Publish job')
  await umbrella.sees('Job published')
  jobs[title] = new URL(umbrella.page.url()).pathname.split('/').pop()
}

const apply = async (user, title) => {
  await user.open(`/student/jobs/${jobs[title]}`)
  await user.click('Apply')
  await user.click('Submit application')
  await user.sees('Application submitted')
}

const savePolicy = async (values) => {
  await tpo.open(POLICY)
  await tpo.sees('Current policy')
  await tpo.fill(values)
  await tpo.click('Review changes')
  await tpo.click('Save policy')
  await tpo.sees('Placement policy saved')
}

test('a student is selected twice, and the default policy ends the search', async () => {
  await tpo.login('tpo@example.com')
  await tpo.isAt('/tpo/dashboard')
  await tpo.open(POLICY)
  await tpo.sees('Never changed. These are the default values.')
  await tpo.sees('No more jobs')
  await tpo.sees('They are not an official policy of your institute')
  await tpo.screenshot('policy-default')

  await tpo.open('/tpo/companies/new')
  await tpo.fill({ representativeName: 'Rep', email: 'policy.company@example.com', password: 'password123', companyName: 'Policy Works' })
  await tpo.submit()
  await tpo.sees('Company account created')
  await umbrella.login('policy.company@example.com')
  await umbrella.isAt('/company/dashboard')
  await publishJob('Base Job', 800000)
  await publishJob('Second Job', 900000)
  await publishJob('Small Raise', 1100000)
  await publishJob('Dream Job', 2000000)

  await pia.register('Pia Policy', 'pia@example.com')
  await pia.login('pia@example.com')
  await pia.isAt('/student/dashboard')
  await pia.open('/student/profile')
  await pia.fill({ rollNumber: 'POLICY01', branch: 'CSE', graduationYear: '2027', cgpa: '9' })
  await pia.submit()
  await pia.sees('Profile created')
  await tpo.open('/tpo/students')
  await tpo.click('Pia Policy')
  await tpo.click('Verify')
  await tpo.click('Verify profile')
  await tpo.sees('Profile verified')
  await apply(pia, 'Base Job')
  await apply(pia, 'Second Job')

  for (const title of ['Base Job', 'Second Job']) {
    await umbrella.open(`/company/jobs/${jobs[title]}/applicants`)
    await umbrella.click('Shortlist Pia Policy')
    await umbrella.click('Shortlist applicant')
    await umbrella.sees('Applicant shortlisted')
    await umbrella.click('Select Pia Policy')
    await umbrella.click('Select applicant')
    await umbrella.sees('Applicant selected')
    const link = await umbrella.page.waitForSelector('a[aria-label="Release offer to Pia Policy"]')
    applications[title] = await link.evaluate((a) => a.getAttribute('href').split('/')[3])
  }

  await pia.open(`/student/jobs/${jobs['Dream Job']}`)
  await pia.sees('Already placed')
  await pia.sees('so you cannot apply for more jobs')
  await pia.sees('Selected by 2 companies, no offer yet')
  await pia.click('View the placement policy')
  await pia.sees('You count as placed, because a company selected you.')
  await pia.screenshot('policy-student-default')
})

test('contradicting settings are explained before anything is saved', async () => {
  await tpo.open(POLICY)
  await tpo.click('Review changes')
  await tpo.sees('Nothing has changed')

  await tpo.fill({ placedStudents: 'DREAM_JOBS' })
  await tpo.click('Review changes')
  await tpo.sees('Enter a minimum salary, a minimum increase, or both')
  await tpo.fill({ dreamMinimumIncrease: '50' })
  await tpo.click('Review changes')
  await tpo.sees('A selected student may not have an accepted offer to compare with')
  await tpo.fill({ placementStartsAt: 'OFFER_ACCEPTANCE', maximumAcceptedOffers: '1' })
  await tpo.click('Review changes')
  await tpo.sees('they could apply but never accept')
  await tpo.screenshot('policy-errors')

  await tpo.fill({ maximumAcceptedOffers: '2' })
  await tpo.click('Review changes')
  await tpo.sees('Change the placement policy?')
  await tpo.sees('pays at least 50% more than the best accepted package')
  await tpo.screenshot('policy-confirm')
  await tpo.click('Cancel')
  await tpo.sees('Never changed')
})

test('from acceptance on, a selected student can still apply', async () => {
  // Another officer has the page open while the policy changes.
  await officer.login('tpo@example.com')
  await officer.isAt('/tpo/dashboard')
  await officer.open(POLICY)
  await officer.sees('Never changed')

  await tpo.click('Review changes')
  await tpo.click('Save policy')
  await tpo.sees('Placement policy saved')
  await tpo.sees('Last changed on')
  await tpo.screenshot('policy-saved')

  await officer.fill({ placedStudents: 'ANY_JOB' })
  await officer.click('Review changes')
  await officer.click('Save policy')
  await officer.sees('was changed after you opened this page')
  await officer.sees('Dream jobs only')

  await pia.open('/notifications')
  await pia.sees('The placement policy changed')
  await (await pia.page.waitForSelector('main a[href="/student/placement-policy"]')).click()
  await pia.isAt('/student/placement-policy')
  await pia.sees('So you do not count as placed yet')
  await pia.open(`/student/jobs/${jobs['Small Raise']}`)
  await pia.sees('You meet the requirements for this job')
})

test('after accepting, only a dream job is open', async () => {
  for (const title of ['Base Job', 'Second Job']) {
    await umbrella.open(`/company/applications/${applications[title]}/offers/new`)
    await umbrella.fill({ employmentType: 'FULL_TIME', joiningDate: '2099-07-01', acceptanceDeadline: '2099-03-01T17:30' })
    await umbrella.submit()
    await umbrella.sees('Offer released')
    offers[title] = new URL(umbrella.page.url()).pathname.split('/').pop()
  }
  await pia.open(`/student/offers/${offers['Base Job']}`)
  await pia.click('Accept offer')
  await pia.sees('From then on you count as placed')
  await pia.click('Accept this offer')
  await pia.sees('Accepted on')

  await pia.open(`/student/jobs/${jobs['Small Raise']}`)
  await pia.sees('Dream jobs pay at least 50% more than your accepted package of ₹8,00,000, which is ₹12,00,000')
  await pia.sees('Already placed')
  await pia.sees('Selected by 2 companies. Offers: 1 waiting, 1 accepted')
  assert.equal(await pia.hasButton('Apply'), false)
  await pia.screenshot('policy-not-dream')
  await pia.open(`/student/jobs/${jobs['Dream Job']}`)
  await pia.sees('Dream job: increase')
  await pia.screenshot('policy-dream')
  await apply(pia, 'Dream Job')
})

test('the maximum of accepted offers stops an old page too', async () => {
  await pia.open(`/student/offers/${offers['Second Job']}`)
  await pia.sees('Accept offer')
  await savePolicy({ placedStudents: 'NO_JOBS', maximumAcceptedOffers: '1' })

  await pia.click('Accept offer')
  await pia.click('Accept this offer')
  await pia.sees('The placement policy allows at most 1, so you cannot accept another one. You can still decline this offer.')
  assert.equal(await pia.hasButton('Accept offer'), false)
  await pia.screenshot('policy-limit')
  await pia.click('Decline')
  await pia.click('Decline this offer')
  await pia.sees('Declined on')
  await pia.open(`/student/offers/${offers['Base Job']}`)
  await pia.sees('Accepted on')
  await pia.open('/student/placement-policy')
  await pia.sees('You cannot apply for more jobs.')
  await pia.screenshot('policy-student')
})

test('verification and batches follow the policy', async () => {
  await quinn.register('Quinn Waiting', 'quinn@example.com')
  await quinn.login('quinn@example.com')
  await quinn.isAt('/student/dashboard')
  await quinn.open('/student/profile')
  await quinn.fill({ rollNumber: 'POLICY02', branch: 'CSE', graduationYear: '2027', cgpa: '9' })
  await quinn.submit()
  await quinn.sees('Profile created')
  const page = `/student/jobs/${jobs['Dream Job']}`
  await quinn.open(page)
  await quinn.sees('Verification needed')
  await savePolicy({ verificationRequired: 'false' })
  await quinn.open(page)
  await quinn.sees('You meet the requirements for this job')

  const year = String(new Date().getFullYear() + 4)
  await tpo.toggle('graduationYears', year)
  await tpo.click('Review changes')
  await tpo.click('Save policy')
  await tpo.sees(year)
  await quinn.sees('Apply')
  await quinn.click('Apply')
  await quinn.click('Submit application')
  await quinn.sees(`The placement policy allows only ${year} graduates to apply now`)
  await quinn.open(page)
  await quinn.sees('Placement policy')
  await quinn.sees('Batch in campus placement')
  await quinn.screenshot('policy-batch')
})

test('the default comes back, and the history shows every change', async () => {
  await tpo.open(POLICY)
  await tpo.sees('Current policy')
  await tpo.toggle('graduationYears', String(new Date().getFullYear() + 4))
  await tpo.fill(DEFAULTS)
  await tpo.click('Review changes')
  await tpo.click('Save policy')
  await tpo.sees('Placement policy saved')
  await tpo.click('View history')
  await tpo.sees('5 of 5 shown')
  const links = await tpo.page.$$('table a')
  await links.at(-1).evaluate((a) => a.click())
  await tpo.sees('Student counts as placed from')
  await tpo.sees('Final selection by a company')
  await tpo.sees('Acceptance of an offer')
  await tpo.screenshot('policy-audit')
})

test('pages work on a phone, and nobody opens the pages of another role', async () => {
  assert.equal(await tpo.overflowsOnMobile(POLICY), false)
  assert.equal(await pia.overflowsOnMobile('/student/placement-policy'), false)
  for (const user of [pia, umbrella]) {
    await user.open(POLICY)
    await user.doesNotSee('Current policy')
    assert.equal(await user.hasButton('Review changes'), false)
  }
})

test('no page logged an error', () => assert.deepEqual(app.problems, []))
