// Interviews: a company schedules rounds, the student joins, the TPO monitors, a decision ends them.
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { after, before, test } from 'node:test'
import { launch } from './browser.mjs'

let app, tpo, hooli, vandelay, nila, omar
const applications = {}
const LINK = 'https://meet.example.com/nila-tech'
const SECRET = 'Internal: strong in SQL'

before(async () => {
  app = await launch()
  ;[tpo, hooli, vandelay, nila, omar] = await Promise.all(Array.from({ length: 5 }, () => app.newUser()))
})
after(() => app.close())

/** Moves an interview to five minutes ago in the throwaway database, as if time had passed. */
const letItStart = (roundName) =>
  execFileSync('psql', [
    ...['-h', '127.0.0.1', '-p', process.env.E2E_DB_PORT, '-U', 'placement_user', '-d', 'campus_placement'],
    ...['-v', 'ON_ERROR_STOP=1', '-c'],
    `UPDATE interviews SET scheduled_at = date_trunc('minute', now() AT TIME ZONE 'Asia/Kolkata') - interval '5 minutes'
     WHERE round_name = '${roundName}' AND status = 'SCHEDULED'`,
  ])

const createStudent = async (user, name, email, rollNumber) => {
  await user.register(name, email)
  await user.login(email)
  await user.isAt('/student/dashboard')
  await user.open('/student/profile')
  await user.fill({ rollNumber, branch: 'CSE', graduationYear: '2027', cgpa: '9' })
  await user.submit()
  await user.sees('Profile created')
  await tpo.open('/tpo/students')
  await tpo.click(name)
  await tpo.click('Verify')
  await tpo.click('Verify profile')
  await tpo.sees('Profile verified')
}

const schedule = async (user, details) => {
  await hooli.open(`/company/applications/${applications[user]}`)
  await hooli.click('Schedule interview')
  const { mode, ...values } = details
  await hooli.choose('mode', mode)
  await hooli.fill(values)
  await hooli.submit()
}

test('a job has two shortlisted applicants', async () => {
  await tpo.login('tpo@example.com')
  await tpo.isAt('/tpo/dashboard')
  for (const [companyName, email] of [['Hooli', 'hooli@example.com'], ['Vandelay', 'vandelay@example.com']]) {
    await tpo.open('/tpo/companies/new')
    await tpo.fill({ representativeName: 'Rep', email, password: 'password123', companyName })
    await tpo.submit()
    await tpo.sees('Company account created')
  }
  await createStudent(nila, 'Nila Sen', 'nila@example.com', 'NILA01')
  await createStudent(omar, 'Omar Ali', 'omar@example.com', 'OMAR01')

  await hooli.login('hooli@example.com')
  await hooli.isAt('/company/dashboard')
  await hooli.open('/company/jobs/new')
  await hooli.fill({
    title: 'Data Engineer',
    description: 'Build pipelines',
    location: 'Hyderabad',
    salary: '900000',
    vacancies: '5',
    applicationDeadline: '2099-01-31',
  })
  await hooli.submit()
  await hooli.sees('Draft saved')
  await hooli.click('Publish')
  await hooli.click('Publish job')
  await hooli.sees('Job published')
  const jobId = new URL(hooli.page.url()).pathname.split('/').pop()

  for (const [user, name] of [[nila, 'Nila Sen'], [omar, 'Omar Ali']]) {
    await user.open(`/student/jobs/${jobId}`)
    await user.click('Apply')
    await user.click('Submit application')
    await user.sees('Application submitted')

    await hooli.open('/company/applications')
    await hooli.click(name)
    await hooli.sees('Interviews can be scheduled while an applicant is shortlisted')
    applications[name] = new URL(hooli.page.url()).pathname.split('/').pop()
    await hooli.click(`Shortlist ${name}`)
    await hooli.click('Shortlist applicant')
    await hooli.sees('Applicant shortlisted')
    await hooli.sees('Schedule the first round')
  }
})

test('the interview form checks every detail', async () => {
  await hooli.open('/company/applications')
  await hooli.click('Interviews for Nila Sen')
  await hooli.isAt(`/company/applications/${applications['Nila Sen']}`)
  await hooli.click('Schedule interview')
  await hooli.sees('Indian time (IST)')
  await hooli.submit()
  await hooli.sees('Round name is required')
  await hooli.sees('Interview date and time are required')
  await hooli.choose('mode', 'Offline')
  await hooli.submit()
  await hooli.sees('Add a venue for an offline interview')
  await hooli.choose('mode', 'Online')
  await hooli.fill({ roundName: 'Technical Round 1', scheduledAt: '2020-01-15T10:30', meetingLink: 'meet.example.com' })
  await hooli.submit()
  await hooli.sees('Enter a full link')
  await hooli.fill({ meetingLink: LINK })
  await hooli.submit()
  await hooli.sees('The interview must be in the future')
  await hooli.screenshot('interview-form')
})

test('company schedules several rounds, but not the same one twice', async () => {
  await schedule('Nila Sen', { mode: 'Online', roundName: 'Technical Round 1', scheduledAt: '2099-01-15T10:30', meetingLink: LINK })
  await hooli.sees('Interview scheduled')
  await hooli.sees('15 Jan 2099, 10:30 am IST')
  assert.equal(await hooli.hasButton('Complete'), false)

  await schedule('Nila Sen', { mode: 'Offline', roundName: 'technical  round 1', scheduledAt: '2099-01-16T10:30', venue: 'Lab 2' })
  await hooli.sees('is already scheduled for this applicant')
  await hooli.fill({ roundName: 'HR Round', scheduledAt: '2099-01-15T11:00', durationMinutes: '10' })
  await hooli.submit()
  await hooli.sees('Enter a whole number from 15 to 480')
  await hooli.fill({ durationMinutes: '45' })
  await hooli.submit()
  await hooli.sees('This student already has an interview at that time')
  await hooli.fill({ scheduledAt: '2099-01-16T10:30' })
  await hooli.submit()
  await hooli.sees('Interview scheduled')
  await hooli.sees('Lab 2')
  await hooli.sees('45 minutes')
  await schedule('Omar Ali', { mode: 'Offline', roundName: 'Omar Round', scheduledAt: '2099-02-20T15:00', venue: 'Lab 5' })
  await hooli.sees('Interview scheduled')
})

test('company reschedules a round', async () => {
  await hooli.open(`/company/applications/${applications['Nila Sen']}`)
  await hooli.click('Reschedule HR Round for Nila Sen')
  await hooli.sees('Reschedule interview')
  await hooli.fill({ scheduledAt: '2099-01-18T16:00', venue: 'Board room' })
  await hooli.submit()
  await hooli.sees('Interview updated')
  await hooli.sees('18 Jan 2099, 4:00 pm IST')
  await hooli.sees('Board room')
  await hooli.screenshot('applicant-interviews')
})

test('student sees the rounds and can join online', async () => {
  await nila.open('/student/dashboard')
  await nila.sees('Next interview')
  await nila.sees('Technical Round 1, Hooli')
  await nila.sees('15 Jan 2099, 10:30 am IST')
  await nila.screenshot('student-dashboard-interview')

  await nila.open('/student/interviews')
  await nila.sees('Board room')
  await nila.sees('No past interviews')
  await nila.doesNotSee('Omar Round')
  const link = await nila.page.$eval('a[aria-label="Join meeting for Technical Round 1"]', (a) => [a.href, a.target, a.rel])
  assert.deepEqual(link, [LINK, '_blank', 'noopener noreferrer'])
  for (const action of ['Reschedule', 'Complete', 'Cancel']) assert.equal(await nila.hasButton(action), false)
  await nila.screenshot('student-interviews')
})

test('company completes a started round with internal feedback', async () => {
  letItStart('Technical Round 1')
  await hooli.open('/company/interviews')
  await hooli.sees('3 of 3 shown')
  await hooli.click('Complete Technical Round 1 for Nila Sen')
  await hooli.sees('Only your company can see this')
  await hooli.fill({ feedback: SECRET })
  await hooli.screenshot('complete-dialog')
  await hooli.click('Mark as completed')
  await hooli.sees('Interview completed')
  await hooli.open(`/company/applications/${applications['Nila Sen']}`)
  await hooli.sees(SECRET)
})

test('feedback is never sent to the student or the TPO', async () => {
  const bodies = []
  for (const user of [nila, tpo]) {
    user.page.on('response', async (response) => {
      if (response.url().includes('/api/')) bodies.push(await response.text().catch(() => ''))
    })
  }
  await nila.open('/student/interviews')
  await nila.sees('Completed')
  await nila.open(`/student/applications/${applications['Nila Sen']}`)
  await nila.sees('Technical Round 1')
  await nila.sees('Completed')
  await nila.doesNotSee('Join meeting')
  await tpo.open('/tpo/interviews')
  await tpo.sees('Technical Round 1')
  await tpo.open(`/tpo/applications/${applications['Nila Sen']}`)
  await tpo.sees('Progress')
  assert.ok(bodies.some((body) => body.includes('Technical Round 1')), 'responses were captured')
  assert.equal(bodies.some((body) => body.includes('Internal') || body.includes('feedback')), false)
})

test('company filters its interviews, and another company sees none', async () => {
  await hooli.open('/company/interviews')
  await hooli.search('omar')
  await hooli.sees('1 of 3 shown')
  await hooli.search('')
  await hooli.filter('Filter by status', 'SCHEDULED')
  await hooli.sees('2 of 3 shown')
  await hooli.filterDate('From date', '2099-01-18')
  await hooli.filterDate('To date', '2099-01-18')
  await hooli.sees('1 of 3 shown')
  await hooli.sees('HR Round')
  await hooli.filterDate('To date', '')
  await hooli.sees('2 of 3 shown')
  await hooli.screenshot('company-interviews')

  await vandelay.login('vandelay@example.com')
  await vandelay.isAt('/company/dashboard')
  await vandelay.open('/company/interviews')
  await vandelay.sees('No interviews yet')
  await vandelay.open(`/company/applications/${applications['Nila Sen']}`)
  await vandelay.sees('Application not found')
})

test('TPO monitors without actions', async () => {
  await tpo.open('/tpo/interviews')
  await tpo.sees('3 of 3 shown')
  await tpo.sees('NILA01')
  await tpo.screenshot('tpo-interviews')
  await tpo.search('nila')
  await tpo.sees('2 of 3 shown')
  await tpo.filter('Filter by status', 'COMPLETED')
  await tpo.sees('1 of 3 shown')
  await tpo.filter('Filter by company', 'Hooli')
  await tpo.sees('1 of 3 shown')
  for (const action of ['Complete', 'Cancel', 'Reschedule']) assert.equal(await tpo.hasButton(action), false)
})

test('a withdrawal cancels scheduled rounds, even on a page left open', async () => {
  await hooli.open(`/company/applications/${applications['Omar Ali']}`)
  await hooli.sees('Omar Round')
  await omar.open(`/student/applications/${applications['Omar Ali']}`)
  await omar.sees('Omar Round')
  await omar.click('Withdraw application for Data Engineer')
  await omar.sees('Interviews still scheduled will be cancelled')
  await omar.click('Withdraw application')
  await omar.sees('Application withdrawn')
  await omar.sees('Cancelled')

  await hooli.click('Cancel Omar Round for Omar Ali')
  await hooli.click('Cancel interview')
  await hooli.sees('This interview is cancelled and cannot be changed')
  await hooli.sees('Withdrawn')
  await hooli.doesNotSee('Schedule interview')
})

test('selecting cancels the remaining rounds and keeps the completed one', async () => {
  await hooli.open(`/company/applications/${applications['Nila Sen']}`)
  await hooli.sees('HR Round')
  await hooli.click('Select Nila Sen')
  await hooli.click('Select applicant')
  await hooli.sees('Applicant selected')
  await hooli.sees('Cancelled')
  await hooli.sees('Completed')
  await hooli.doesNotSee('Schedule interview')

  await nila.open('/student/interviews')
  await nila.sees('No upcoming interviews')
  await nila.sees('Cancelled')
  await nila.sees('Completed')
})

test('a rejection needs a reason, which only the company and the TPO can read', async () => {
  const REASON = 'Needs more practice with SQL'
  execFileSync('psql', [
    ...['-h', '127.0.0.1', '-p', process.env.E2E_DB_PORT, '-U', 'placement_user', '-d', 'campus_placement'],
    ...['-v', 'ON_ERROR_STOP=1', '-c', `UPDATE applications SET status = 'APPLIED' WHERE id = ${Number(applications['Omar Ali'])}`],
  ])
  await hooli.open(`/company/applications/${applications['Omar Ali']}`)
  await hooli.click('Reject Omar Ali')
  await hooli.sees('The student does not see it')
  await hooli.click('Reject applicant')
  await hooli.sees('Enter a reason')
  await hooli.fill({ reason: REASON })
  await hooli.screenshot('reject-dialog')
  await hooli.click('Reject applicant')
  await hooli.sees('Applicant rejected')
  await hooli.sees(REASON)
  await hooli.sees('Rejected by')
  await tpo.open(`/tpo/applications/${applications['Omar Ali']}`)
  await tpo.sees(REASON)
  await omar.open(`/student/applications/${applications['Omar Ali']}`)
  await omar.sees('Rejected')
  await omar.doesNotSee(REASON)
})

test('dashboards show interview counts', async () => {
  const counts = async (user, path) => {
    await user.open(path)
    await user.sees('Upcoming')
    return user.page.evaluate(() => {
      const card = [...document.querySelectorAll('section')].find((el) => el.querySelector('h2')?.innerText === 'Interviews')
      return [...card.querySelectorAll('dt')].map((dt) => `${dt.innerText} ${dt.nextElementSibling.innerText}`)
    })
  }
  assert.deepEqual(await counts(hooli, '/company/dashboard'), ['Upcoming 0', 'Completed 1'])
  assert.deepEqual(await counts(tpo, '/tpo/dashboard'), ['Upcoming 0', 'Completed 1'])
  assert.deepEqual(await counts(nila, '/student/dashboard'), ['Upcoming 0'])
})

test('interview pages fit a phone screen', async () => {
  const pages = [
    [hooli, ['/company/interviews', `/company/applications/${applications['Nila Sen']}`]],
    [nila, ['/student/interviews', `/student/applications/${applications['Nila Sen']}`]],
    [tpo, ['/tpo/interviews']],
  ]
  for (const [user, paths] of pages) {
    for (const path of paths) assert.equal(await user.overflowsOnMobile(path), false, path)
  }
})

test('no unexpected browser errors', () => assert.deepEqual(app.problems, []))
