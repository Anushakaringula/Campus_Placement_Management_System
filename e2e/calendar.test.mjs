// The unified calendar: every role sees its own records in March 2097, which no other test uses.
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { after, before, test } from 'node:test'
import { launch } from './browser.mjs'

let app, tpo, chrono, cora
let jobId, applicationId

const sql = (statement) =>
  execFileSync('psql', [
    ...['-q', '-v', 'ON_ERROR_STOP=1', '-h', '127.0.0.1', '-p', process.env.E2E_DB_PORT],
    ...['-U', 'placement_user', '-d', 'campus_placement', '-c', statement],
  ])

const lastPart = (user) => new URL(user.page.url()).pathname.split('/').pop()

/** An entry of the calendar by a part of its text. */
const entryWith = (user, text) =>
  user.page.waitForFunction((t) => [...document.querySelectorAll('main button')].find((b) => b.textContent.includes(t)), {}, text)
/** Ticks or unticks a filter by its text. */
const toggle = (user, text) =>
  user.page.$$eval('main fieldset label', (all, t) => all.find((label) => label.innerText.trim() === t).click(), text)

before(async () => {
  app = await launch()
  ;[tpo, chrono, cora] = await Promise.all(Array.from({ length: 3 }, () => app.newUser()))
})
after(() => app.close())

test('a company and a student have entries in one month', async () => {
  await tpo.login('tpo@example.com')
  await tpo.isAt('/tpo/dashboard')
  await tpo.open('/tpo/companies/new')
  await tpo.fill({ representativeName: 'Rep', email: 'chrono@example.com', password: 'password123', companyName: 'Chrono Ltd' })
  await tpo.submit()
  await tpo.sees('Company account created')
  await tpo.createSlot('2097-03-20')

  await cora.register('Cora Lender', 'cora@example.com')
  await cora.login('cora@example.com')
  await cora.isAt('/student/dashboard')
  await cora.open('/student/profile')
  await cora.fill({ rollNumber: 'CHRONO1', branch: 'CSE', graduationYear: '2097', cgpa: '9' })
  await cora.submit()
  await cora.sees('Profile created')
  await tpo.open('/tpo/students')
  await tpo.click('Cora Lender')
  await tpo.click('Verify')
  await tpo.click('Verify profile')
  await tpo.sees('Profile verified')

  await chrono.login('chrono@example.com')
  await chrono.isAt('/company/dashboard')
  await chrono.open('/company/jobs/new')
  await chrono.fill({ title: 'Clock Maker', description: 'Work', location: 'Pune', salary: '900000', vacancies: '5', applicationDeadline: '2097-03-05' })
  await chrono.submit()
  await chrono.sees('Draft saved')
  await chrono.click('Publish')
  await chrono.click('Publish job')
  await chrono.sees('Job published')
  jobId = lastPart(chrono)

  await cora.open(`/student/jobs/${jobId}`)
  await cora.click('Apply')
  await cora.click('Submit application')
  await cora.sees('Application submitted')
  await chrono.open(`/company/jobs/${jobId}/applicants`)
  await chrono.click('Shortlist Cora Lender')
  await chrono.click('Shortlist applicant')
  await chrono.sees('Applicant shortlisted')
  await chrono.click('Interviews for Cora Lender')
  await chrono.page.waitForFunction(() => location.pathname.startsWith('/company/applications/'))
  applicationId = lastPart(chrono)
  await chrono.click('Schedule interview')
  await chrono.choose('mode', 'Offline')
  await chrono.fill({ roundName: 'Gear talk', scheduledAt: '2097-03-12T10:00', venue: 'Tower' })
  await chrono.submit()
  await chrono.sees('Interview scheduled')
  // Two interviews cannot overlap, but a recruitment round can. Another interview was called off.
  sql(`INSERT INTO interviews (application_id, round_name, scheduled_at, mode, venue, status) VALUES
       (${applicationId}, 'Dropped talk', '2097-03-13 10:30', 'OFFLINE', 'Lab 2', 'CANCELLED');
       WITH round AS (
         INSERT INTO recruitment_rounds (job_id, sequence_number, type, name, mandatory, status, scheduled_at, opened_at)
         VALUES (${jobId}, 1, 'APTITUDE', 'Spring talk', TRUE, 'OPEN', '2097-03-12 10:30', now()) RETURNING id)
       INSERT INTO round_results (round_id, application_id, status, version) SELECT id, ${applicationId}, 'PENDING', 0 FROM round`)
})

test('the student sees deadlines and interviews, a conflict, and reaches the application', async () => {
  await cora.open('/student/dashboard')
  await cora.click('Calendar')
  await cora.isAt('/student/calendar')
  await cora.sees('Coming up')
  await cora.open('/student/calendar?view=month&day=2097-03-01')
  await cora.sees('March 2097')
  await cora.sees('Clock Maker')
  await cora.sees('Gear talk')
  await cora.doesNotSee('Dropped talk')
  await cora.doesNotSee('Drive slot')
  await cora.screenshot('calendar-student')

  await toggle(cora, 'Cancelled entries')
  await cora.sees('Dropped talk')
  await toggle(cora, 'Interview')
  await cora.doesNotSee('Gear talk')
  assert.ok(cora.page.url().includes('hide=INTERVIEW'), 'filters are kept in the address')
  await cora.page.reload()
  await cora.sees('Clock Maker')
  await cora.doesNotSee('Gear talk')
  await toggle(cora, 'Interview')

  const entry = await entryWith(cora, 'Gear talk')
  assert.match(await entry.evaluate((el) => el.textContent), /^12 Mar 2097, 10:00 am ?Gear talk, conflict, 10:00 am.*, Interview, /)
  await entry.click()
  await cora.sees('Possible conflict')
  await cora.sees('Overlaps with Spring talk')
  await cora.sees('10:00 am to 11:00 am IST')
  await cora.screenshot('calendar-details')
  await cora.click('Open the application')
  await cora.isAt(`/student/applications/${applicationId}`)
})

test('week, agenda, next, previous and today', async () => {
  await cora.open('/student/calendar?view=month&day=2097-03-12')
  await cora.sees('Gear talk')
  await cora.click('Week')
  await cora.sees('11 Mar 2097 to 17 Mar 2097')
  await cora.sees('Spring talk')
  await cora.doesNotSee('Clock Maker')
  await cora.screenshot('calendar-week')
  await cora.click('Previous week')
  await cora.sees('4 Mar 2097 to 10 Mar 2097')
  await cora.sees('Clock Maker')
  await cora.click('Agenda')
  await cora.sees('March 2097')
  await cora.sees('Spring talk')
  await cora.screenshot('calendar-agenda')
  await cora.click('Next month')
  await cora.sees('April 2097')
  await cora.sees('Nothing in these days')
  await cora.click('Today')
  await cora.doesNotSee('April 2097')
  assert.ok(!cora.page.url().includes('day='))
})

test('the company requests a free slot from its calendar', async () => {
  await chrono.open('/company/calendar?view=month&day=2097-03-01')
  await chrono.sees('Available slot')
  await chrono.sees('Clock Maker')
  await chrono.screenshot('calendar-company')
  await (await entryWith(chrono, 'Available slot')).click()
  await chrono.click('Request this slot')
  await chrono.page.waitForFunction(() => /^\/company\/slots\/\d+\/book$/.test(location.pathname))
})

test('the TPO sees all of it and filters by company', async () => {
  await tpo.open('/tpo/calendar?view=month&day=2097-03-01')
  await tpo.sees('Available slot')
  await tpo.sees('Gear talk')
  const option = await tpo.page.waitForFunction(() =>
    [...document.querySelectorAll('select[aria-label="Filter by company"] option')].find((o) => o.text === 'Chrono Ltd')?.value,
  )
  await tpo.filter('Filter by company', await option.jsonValue())
  await tpo.doesNotSee('Available slot')
  await tpo.sees('Gear talk')
  await tpo.screenshot('calendar-tpo')
  await (await entryWith(tpo, 'Gear talk')).click()
  await tpo.sees('Cora Lender')
  await tpo.click('Open the application')
  await tpo.isAt(`/tpo/applications/${applicationId}`)
  await cora.open('/tpo/calendar')
  await cora.isAt('/unauthorized')
})

test('a phone starts with the agenda, and no view is too wide', async () => {
  for (const [user, role] of [[cora, 'student'], [chrono, 'company'], [tpo, 'tpo']]) {
    for (const view of ['', '&view=month', '&view=week']) {
      assert.equal(await user.overflowsOnMobile(`/${role}/calendar?day=2097-03-12${view}`), false, role + view)
    }
  }
})

test('no page logged an error', () => assert.deepEqual(app.problems, []))
