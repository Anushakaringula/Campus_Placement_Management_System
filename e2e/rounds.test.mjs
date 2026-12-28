// Recruitment rounds: a company plans and runs them, students follow their timeline, the TPO sees the numbers.
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { after, before, test } from 'node:test'
import { launch } from './browser.mjs'

let app, tpo, stark, jobId
const students = {}
const applications = {}
const SECRET = 'Internal: copied from a neighbour'
const CORRECTION = 'Question 4 was marked wrongly'
const NAMES = ['Ravi One', 'Sita Two', 'Tara Three']
/** Sita after a correction. */
const QUALIFIED = ['Ravi One', 'Sita Two']

before(async () => {
  app = await launch()
  ;[tpo, stark] = await Promise.all([app.newUser(), app.newUser()])
  for (const name of NAMES) students[name] = await app.newUser()
})
after(() => app.close())

const sql = (statement) =>
  execFileSync('psql', [
    ...['-h', '127.0.0.1', '-p', process.env.E2E_DB_PORT, '-U', 'placement_user', '-d', 'campus_placement'],
    ...['-v', 'ON_ERROR_STOP=1', '-c', statement],
  ])
const PAST = `date_trunc('minute', now() AT TIME ZONE 'Asia/Kolkata') - interval '5 minutes'`
/** Moves a round to five minutes ago in the throwaway database, as if time had passed. */
const letRoundStart = (name) => sql(`UPDATE recruitment_rounds SET scheduled_at = ${PAST} WHERE name = '${name}'`)

const roundsPath = () => `/company/jobs/${jobId}/rounds`
const tick = (user, label) => user.page.waitForSelector(`input[aria-label="${label}"]:not(:disabled)`).then((box) => box.click())
const setResult = (name, value) => stark.filter(`Result of ${name}`, value)

const addRound = async ({ type, name, mandatory = 'true', ...values }) => {
  await stark.open(`${roundsPath()}/new`)
  await stark.fill({ type, name, mandatory })
  if (values.mode) {
    await stark.fill({ mode: values.mode })
    delete values.mode
  }
  await stark.fill(values)
  await stark.submit()
  await stark.sees('Round added')
}

test('three students apply for a job', async () => {
  await tpo.login('tpo@example.com')
  await tpo.isAt('/tpo/dashboard')
  await tpo.open('/tpo/companies/new')
  await tpo.fill({ representativeName: 'Rep', email: 'cyberdyne@example.com', password: 'password123', companyName: 'Cyberdyne' })
  await tpo.submit()
  await tpo.sees('Company account created')

  await stark.login('cyberdyne@example.com')
  await stark.isAt('/company/dashboard')
  await stark.open('/company/jobs/new')
  await stark.fill({
    title: 'Robotics Engineer',
    description: 'Build robots',
    location: 'Hyderabad',
    salary: '1200000',
    vacancies: '5',
    applicationDeadline: '2099-01-31',
  })
  await stark.submit()
  await stark.sees('Draft saved')
  await stark.click('Publish')
  await stark.click('Publish job')
  await stark.sees('Job published')
  jobId = new URL(stark.page.url()).pathname.split('/').pop()

  for (const [index, name] of NAMES.entries()) {
    const user = students[name]
    const email = `round${index}@example.com`
    await user.register(name, email)
    await user.login(email)
    await user.isAt('/student/dashboard')
    await user.open('/student/profile')
    await user.fill({ rollNumber: `ROUND0${index}`, branch: 'CSE', graduationYear: '2027', cgpa: '9' })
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
    await user.open('/student/applications')
    applications[name] = await user.page
      .waitForSelector('a[href^="/student/applications/"]')
      .then((link) => link.evaluate((a) => a.getAttribute('href').split('/').pop()))
  }
})

test('company plans the rounds', async () => {
  await stark.open(`/company/jobs/${jobId}`)
  await stark.click('Recruitment rounds')
  await stark.sees('No rounds')
  await stark.click('Add round')
  await stark.submit()
  await stark.sees('Choose a round type')
  await stark.sees('Round name is required')
  await stark.fill({ mode: 'OFFLINE' })
  await stark.submit()
  await stark.sees('Add a venue for an offline round')
  await stark.screenshot('round-form')

  await addRound({ type: 'HR_INTERVIEW', name: 'HR talk' })
  await addRound({ type: 'APTITUDE', name: 'Aptitude', mode: 'OFFLINE', scheduledAt: '2099-02-01T10:00', venue: 'Lab 7', instructions: 'Bring your ID card' })
  await addRound({ type: 'CUSTOM', name: 'Mistake', mandatory: 'false' })
  await stark.click('Move Aptitude up')
  await stark.sees('1. Aptitude')
  await stark.sees('2. HR talk')
  await stark.click('Delete Mistake')
  await stark.click('Delete round')
  await stark.sees('Round deleted')
  await stark.doesNotSee('3. Mistake')
  await stark.sees('No shortlisted applicant can take part')
  await stark.sees('Aptitude is mandatory and comes first')
  await stark.screenshot('rounds-planned')
})

test('company shortlists everybody in one step', async () => {
  await stark.open(`/company/jobs/${jobId}/applicants`)
  await stark.sees('Choose applicants to shortlist or select several at once')
  await tick(stark, 'Choose all shown applicants')
  await stark.click('Shortlist 3 applicants')
  await stark.click('Shortlist all')
  await stark.sees('3 applicants shortlisted')
  await stark.screenshot('bulk-shortlist')
})

test('opening a round invites the students and fixes the process', async () => {
  await stark.open(roundsPath())
  await stark.click('Open Aptitude')
  await stark.sees('3 applicants will be invited')
  await stark.click('Open and invite')
  await stark.sees('Round opened')
  await stark.sees('Recruitment has started')
  assert.equal(await stark.hasButton('Delete'), false)

  const ravi = students['Ravi One']
  await ravi.open('/notifications')
  await ravi.sees('You are invited: Aptitude')
  await ravi.open(`/student/applications/${applications['Ravi One']}`)
  await ravi.sees('Recruitment process')
  await ravi.sees('0 of 2 rounds finished')
  await ravi.sees('You are invited')
  await ravi.sees('Lab 7')
  await ravi.sees('Bring your ID card')
  await ravi.sees('Upcoming')
})

test('company tells the students about a new venue', async () => {
  await stark.click('Edit Aptitude')
  await stark.sees('Only the schedule and the instructions can still be changed')
  await stark.fill({ venue: 'Main hall' })
  await stark.submit()
  await stark.sees('Round updated')
  await students['Sita Two'].open('/notifications')
  await students['Sita Two'].sees('Round changed: Aptitude')
})

test('a cancelled mandatory round is repeated, and the students are told why', async () => {
  await stark.open(roundsPath())
  await stark.click('Cancel Aptitude')
  await stark.sees('the same round is added again')
  await stark.click('Cancel this round')
  await stark.sees('Enter a reason')
  await stark.fill({ reason: 'Power cut in the main hall' })
  await stark.screenshot('cancel-round')
  await stark.click('Cancel this round')
  await stark.sees('Round cancelled')
  await stark.sees('Reason: Power cut in the main hall')
  await stark.sees('2. Aptitude')
  await stark.sees('repeats a cancelled round')
  await stark.sees('3. HR talk')
  await stark.sees('Cannot be opened yet. Add the date')
  await stark.sees('Aptitude is mandatory and comes first')

  const ravi = students['Ravi One']
  await ravi.open('/notifications')
  await ravi.sees('Round cancelled: Aptitude')
  await ravi.open(`/student/applications/${applications['Ravi One']}`)
  await ravi.sees('Reason: Power cut in the main hall')
  await ravi.sees('0 of 2 rounds finished')
  await ravi.screenshot('student-cancelled-round')

  await stark.click('Edit Aptitude')
  await stark.fill({ scheduledAt: '2099-02-05T10:00' })
  await stark.submit()
  await stark.sees('Round updated')
  await stark.click('Open Aptitude')
  await stark.click('Open and invite')
  await stark.sees('Round opened')
  await stark.screenshot('round-replaced')
})

test('company records results in bulk, and students do not see them yet', async () => {
  await stark.open(roundsPath())
  await stark.click('Candidates of Aptitude')
  await stark.sees('3 of 3 shown')
  await setResult('Ravi One', 'PASSED')
  await stark.click('Save changes (1)')
  await stark.sees('Attendance and results can be recorded from')

  letRoundStart('Aptitude')
  await tick(stark, 'Choose all shown candidates')
  await stark.click('Mark chosen as Passed')
  await stark.sees('Save your changes before publishing')
  await setResult('Sita Two', 'FAILED')
  await setResult('Tara Three', 'PRESENT')
  const feedback = await stark.page.waitForSelector('input[aria-label="Feedback for Sita Two"]')
  await feedback.type(SECRET)
  await stark.screenshot('round-results-editing')
  await stark.click('Save changes (3)')
  await stark.sees('3 results saved')
  await stark.sees('Still missing: 1')
  assert.equal(await stark.hasButton('Publish results'), false)

  const sita = students['Sita Two']
  await sita.open(`/student/applications/${applications['Sita Two']}`)
  await sita.sees('Waiting for the result')
  await sita.doesNotSee('Not passed')
})

test('the TPO sees attendance before, and results only after publishing', async () => {
  await tpo.open('/tpo/recruitment')
  await tpo.sees('Robotics Engineer')
  await tpo.sees('0 of 2')
  await tpo.click('Robotics Engineer')
  await tpo.sees('Not published')
  await tpo.sees('3 (100%)')

  await setResult('Tara Three', 'ABSENT')
  await stark.click('Save changes (1)')
  await stark.sees('Result saved')
  await stark.click('Publish results')
  await stark.sees('1 passed, 1 failed, 1 absent')
  await stark.click('Publish to students')
  await stark.sees('Results published')
  await stark.doesNotSee('Save changes')

  await tpo.open(`/tpo/recruitment/${jobId}`)
  await tpo.sees('1 (33%)')
  await tpo.sees('2 (67%)')
  assert.equal(await tpo.hasButton('Publish results'), false)
  await tpo.screenshot('tpo-recruitment')
})

test('each student sees the own result, and never the feedback', async () => {
  for (const [name, text] of [['Ravi One', 'Passed'], ['Sita Two', 'Not passed'], ['Tara Three', 'Absent']]) {
    await students[name].open(`/student/applications/${applications[name]}`)
    await students[name].sees(text)
    await students[name].doesNotSee(SECRET)
  }
  await students['Sita Two'].sees('Did not take part')
  await students['Sita Two'].sees('1 of 2 rounds finished')
  await students['Sita Two'].sees('Rejected')
  await students['Sita Two'].screenshot('student-timeline')
  await students['Sita Two'].open('/notifications')
  await students['Sita Two'].sees('your application has ended')
})

test('a wrong result is corrected, which reopens the application', async () => {
  await stark.open(roundsPath())
  await stark.click('Candidates of Aptitude')
  await stark.click('Correct the result of Sita Two')
  await stark.sees('the application is opened again')
  await stark.click('Correct result')
  await stark.sees('Choose the correct result')
  await stark.fill({ status: 'PASSED', reason: CORRECTION })
  await stark.screenshot('correct-result')
  await stark.click('Correct result')
  await stark.sees('Result corrected')
  await stark.sees(`Failed to Passed. ${CORRECTION}`)
  await stark.screenshot('corrected-results')

  const sita = students['Sita Two']
  await sita.open(`/student/applications/${applications['Sita Two']}`)
  await sita.sees('Shortlisted')
  await sita.sees('Passed')
  await sita.doesNotSee(CORRECTION)
  await sita.open('/notifications')
  await sita.sees('Result corrected: Aptitude')
  await sita.sees('Your application is open again')
  await sita.doesNotSee(CORRECTION)
})

test('the interview round uses the interview schedule, and only then can the company select', async () => {
  await stark.open(`/company/applications/${applications['Ravi One']}`)
  await stark.sees('can be selected after passing every mandatory round')
  assert.equal(await stark.hasButton('Select'), false)

  await stark.open(roundsPath())
  await stark.click('Open HR talk')
  await stark.click('Open and invite')
  await stark.sees('Round opened')
  for (const [index, name] of QUALIFIED.entries()) {
    await stark.open(roundsPath())
    await stark.click('Candidates of HR talk')
    await stark.click(`Schedule interview for ${name}`)
    await stark.sees('Schedule interview')
    assert.equal(await stark.page.$eval('input[name=roundName]', (input) => input.value), 'HR talk')
    await stark.fill({ scheduledAt: `2099-03-01T1${index}:00`, mode: 'OFFLINE' })
    await stark.fill({ venue: 'Office 3' })
    await stark.submit()
    await stark.sees('Interview scheduled')
  }

  sql(`UPDATE interviews SET scheduled_at = ${PAST} WHERE round_name = 'HR talk'`)
  await stark.open(roundsPath())
  await stark.click('Candidates of HR talk')
  await setResult('Ravi One', 'PASSED')
  await stark.click('Save changes (1)')
  await stark.sees('has no completed interview in this round')
  await stark.screenshot('interview-round')

  for (const name of QUALIFIED) {
    await stark.open(`/company/applications/${applications[name]}`)
    await stark.click(`Complete HR talk for ${name}`)
    await stark.click('Mark as completed')
    await stark.sees('Interview completed')
  }
  await stark.open(roundsPath())
  await stark.click('Candidates of HR talk')
  for (const name of QUALIFIED) await setResult(name, 'PASSED')
  await stark.click('Save changes (2)')
  await stark.sees('2 results saved')
  await stark.click('Publish results')
  await stark.click('Publish to students')
  await stark.sees('Results published')
})

test('company selects all qualified applicants in one step', async () => {
  await stark.open(`/company/jobs/${jobId}/applicants`)
  await stark.sees('3 of 3 shown')
  assert.equal(await stark.page.$eval('input[aria-label="Choose Tara Three"]', (box) => box.disabled), true)
  await tick(stark, 'Choose all shown applicants')
  await stark.click('Select 2 applicants')
  await stark.sees('This cannot be undone')
  await stark.click('Select all')
  await stark.sees('2 applicants selected')
  await stark.screenshot('bulk-select')
  await students['Ravi One'].open(`/student/applications/${applications['Ravi One']}`)
  await students['Ravi One'].sees('2 of 2 rounds finished')
  await students['Ravi One'].sees('Selected')

  // The selection depends on this result now.
  await stark.open(roundsPath())
  await stark.click('Candidates of HR talk')
  await stark.click('Correct the result of Ravi One')
  await stark.fill({ status: 'FAILED', reason: 'Mistake' })
  await stark.click('Correct result')
  await stark.sees('already selected')
})

test('pages work on a phone, and nobody opens the pages of another role', async () => {
  await stark.open(roundsPath())
  const link = await stark.page.waitForSelector('a[aria-label="Candidates of Aptitude"]')
  const candidates = await link.evaluate((a) => a.getAttribute('href'))
  assert.equal(await stark.overflowsOnMobile(roundsPath()), false)
  assert.equal(await stark.overflowsOnMobile(candidates), false)
  assert.equal(await stark.overflowsOnMobile(`${roundsPath()}/new`), false)
  assert.equal(await tpo.overflowsOnMobile(`/tpo/recruitment/${jobId}`), false)
  assert.equal(await students['Ravi One'].overflowsOnMobile(`/student/applications/${applications['Ravi One']}`), false)
  await students['Ravi One'].open(roundsPath())
  await students['Ravi One'].isAt('/unauthorized')
  await stark.open('/tpo/recruitment')
  await stark.isAt('/unauthorized')
  assert.deepEqual(app.problems, [])
})
