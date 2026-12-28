// Notifications: the bell, the history page, reading, links to records, and one email after a commit.
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { after, before, test } from 'node:test'
import { PASSWORD, launch } from './browser.mjs'
import { openMailbox } from './mailbox.mjs'

let app, mailbox, tpo, company, student, jobPath, applicationPath
const STUDENT = 'notify.student@example.com'

const sql = (statement) =>
  execFileSync('psql', [
    ...['-q', '-v', 'ON_ERROR_STOP=1', '-h', '127.0.0.1', '-p', process.env.E2E_DB_PORT],
    ...['-U', 'placement_user', '-d', 'campus_placement', '-c', statement],
  ])

/** What the page does when its tab becomes visible again. Saves waiting for the next poll. */
const returnToTab = (user) => user.page.evaluate(() => document.dispatchEvent(new Event('visibilitychange')))
const badge = (user) => user.page.$eval('header button[aria-label^="Notifications"]', (el) => el.innerText.trim())
const bell = (unread) => (unread ? `Notifications, ${unread} unread` : 'Notifications')
const hasBell = (user, unread) =>
  user.page.waitForSelector(`header button[aria-label="${bell(unread)}"]`).catch(async () => {
    throw new Error(`Expected ${unread} unread, but the bell shows "${await badge(user)}"`)
  })
const panelIsOpen = async (user) => Boolean(await user.page.$('#recent-notifications'))

before(async () => {
  app = await launch()
  mailbox = await openMailbox(Number(process.env.E2E_SMTP_PORT))
  ;[tpo, company, student] = await Promise.all([app.newUser(), app.newUser(), app.newUser()])

  await tpo.login('tpo@example.com')
  await tpo.isAt('/tpo/dashboard')
  await tpo.open('/tpo/companies/new')
  await tpo.fill({
    representativeName: 'Notify Rep',
    email: 'notify.company@example.com',
    password: PASSWORD,
    companyName: 'Notify Co',
  })
  await tpo.submit()
  await tpo.sees('Company account created')
  await company.login('notify.company@example.com')
  await company.isAt('/company/dashboard')

  await student.register('Notify Student', STUDENT)
  await student.login(STUDENT)
  await student.isAt('/student/dashboard')
})
after(async () => {
  mailbox?.close()
  await app.close()
})

test('a new user has an empty list', async () => {
  await hasBell(student, 0)
  assert.equal(await badge(student), '')
  await student.click('Notifications')
  await student.sees('No notifications yet')
  await student.click('View all notifications')
  await student.isAt('/notifications')
  await student.sees('News about your records appears here.')
  assert.equal(await panelIsOpen(student), false)
})

test('a verified student is told, also about a job that fits', async () => {
  await student.open('/student/profile')
  await student.fill({ rollNumber: 'NOTIFY01', branch: 'CSE', graduationYear: '2027', cgpa: '9' })
  await student.submit()
  await student.sees('Profile created')
  // The TPO finds the profile through the bell. Earlier files left other notifications there.
  await returnToTab(tpo)
  await (await tpo.page.waitForSelector('header button[aria-label^="Notifications"]')).click()
  await tpo.click('View all notifications')
  await tpo.sees('New profile to verify: Notify Student')
  await tpo.page.$$eval('main li a', (links) => links.find((a) => a.innerText.includes('Notify Student')).click())
  await tpo.page.waitForFunction(() => /^\/tpo\/students\/\d+$/.test(location.pathname))
  await tpo.click('Verify')
  await tpo.click('Verify profile')
  await tpo.sees('Profile verified')
  await returnToTab(student)
  await hasBell(student, 1)

  await company.open('/company/jobs/new')
  await company.fill({
    title: 'Notify Engineer',
    description: 'Build APIs',
    location: 'Hyderabad',
    salary: '900000',
    vacancies: '5',
    applicationDeadline: '2099-01-31',
  })
  await company.submit()
  await company.sees('Draft saved')
  await company.click('Publish')
  await company.click('Publish job')
  await company.sees('Job published')
  jobPath = new URL(company.page.url()).pathname.replace('/company/', '/student/')
  await returnToTab(student)
  await hasBell(student, 2)
})

test('the bell opens the record and marks the notification as read', async () => {
  await student.click(bell(2))
  await student.sees('Your profile is verified')
  await student.screenshot('notification-bell')
  await student.page.keyboard.press('Escape')
  assert.equal(await panelIsOpen(student), false)
  await student.click(bell(2))
  await student.page.waitForSelector('#recent-notifications li')
  await student.page.click('main')
  assert.equal(await panelIsOpen(student), false)

  await student.click(bell(2))
  await (await student.page.waitForSelector(`#recent-notifications a[href="${jobPath}"]`)).click()
  await student.isAt(jobPath)
  await student.sees('Notify Engineer')
  await hasBell(student, 1)
  assert.equal(await panelIsOpen(student), false)
})

test('the company hears about the application', async () => {
  await student.click('Apply')
  await student.click('Submit application')
  await student.sees('Application submitted')
  await returnToTab(company)
  await hasBell(company, 1)
  await company.click(bell(1))
  await (await company.page.waitForSelector('#recent-notifications a[href^="/company/applications/"]')).click()
  await company.sees('Interviews can be scheduled while an applicant is shortlisted')
  applicationPath = new URL(company.page.url()).pathname
  await hasBell(company, 0)
})

test('an interview is announced in the application and by email, and an open page is updated', async () => {
  await student.open('/student/interviews')
  await student.sees('My interviews')
  await company.click('Shortlist Notify Student')
  await company.click('Shortlist applicant')
  await company.sees('Applicant shortlisted')
  await company.open(`${applicationPath}/interviews/new`)
  await company.choose('mode', 'Offline')
  await company.fill({ roundName: 'Technical', scheduledAt: '2099-01-15T10:30', venue: 'Seminar Hall 2' })
  await company.submit()
  await company.sees('Interview scheduled')

  const { text } = await mailbox.next(STUDENT, /^Subject: Interview scheduled/m)
  assert.match(text, /\/student\/interviews/)

  await returnToTab(student)
  await hasBell(student, 3)
  assert.equal((await student.page.$eval('main', (el) => el.innerText)).includes('Seminar Hall 2'), false)
  await student.click(bell(3))
  await (await student.page.waitForSelector('#recent-notifications a[href="/student/interviews"]')).click()
  await student.page.waitForFunction(() => document.querySelector('main').innerText.includes('Seminar Hall 2'))
  await hasBell(student, 2)
})

test('the history marks one or all as read and keeps the bell in step', async () => {
  await student.open('/notifications?show=unread')
  await student.sees('2 of 2 shown')
  await student.click('Mark as read: Your profile is verified')
  await hasBell(student, 1)
  await student.screenshot('notification-history')

  // The list in the bell was not loaded again by the page, but both know what was read.
  await student.click('Mark all as read')
  await hasBell(student, 0)
  await student.open('/notifications?show=unread')
  await student.sees('You have read everything.')
  await student.filter('Show notifications', '')
  await student.sees('4 of 4 shown')
})

test('pages, a new arrival and a large count', async () => {
  sql(`INSERT INTO notifications (user_id, type, title, message, resource_id, repeatable, created_at)
       SELECT u.id, 'PROFILE_VERIFIED', 'Old news ' || i, 'Text', 1, TRUE, timestamp '2026-01-01' + i * interval '1 minute'
       FROM users u, generate_series(1, 120) i WHERE u.email = '${STUDENT}'`)
  await returnToTab(student)
  await hasBell(student, 120)
  assert.equal(await badge(student), '99+')
  // The open page showed the new ones by itself.
  await student.sees('Page 1 of 7')
  await student.click('Next')
  await student.sees('Page 2 of 7')
  await student.sees('Old news 100')
  await student.click('Mark all as read')
  await hasBell(student, 0)
})

test('a failed request can be tried again', async () => {
  const { page } = student
  let failing = true
  await page.setRequestInterception(true)
  const intercept = (request) =>
    failing && request.url().includes('/api/notifications?') ? request.abort() : request.continue()
  page.on('request', intercept)
  await student.open('/notifications')
  await student.sees('Try again')
  failing = false
  await student.click('Try again')
  await student.sees('Page 1 of 7')
  page.off('request', intercept)
  await page.setRequestInterception(false)
})

test('signing in returns to the notifications page', async () => {
  const visitor = await app.newUser()
  await visitor.open('/notifications')
  await visitor.isAt('/login')
  await visitor.fill({ email: 'notify.company@example.com', password: PASSWORD })
  await visitor.submit()
  await visitor.isAt('/notifications')
  await visitor.sees('New application')
})

test('the page and the bell fit a phone screen', async () => {
  assert.equal(await student.overflowsOnMobile('/notifications'), false)
  await student.page.setViewport({ width: 375, height: 740 })
  await student.click('Notifications')
  await student.page.waitForSelector('#recent-notifications li')
  await student.screenshot('mobile-notification-bell')
  const inside = await student.page.$eval('#recent-notifications', (el) => {
    const { left, right, bottom } = el.getBoundingClientRect()
    return left >= 0 && right <= innerWidth && bottom <= innerHeight
  })
  assert.equal(inside, true)
})

test('no unexpected browser errors', () => assert.deepEqual(app.problems, []))
