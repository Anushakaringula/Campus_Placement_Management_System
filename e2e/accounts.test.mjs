// Registration, login, sessions, route guards and the student profile.
import assert from 'node:assert/strict'
import { after, before, test } from 'node:test'
import { launch } from './browser.mjs'
import { openMailbox } from './mailbox.mjs'

let app
let student
let mailbox

before(async () => {
  app = await launch()
  mailbox = await openMailbox()
  student = await app.newUser()
})
after(() => app.close())

test('visitors are sent to login', async () => {
  await student.open('/')
  await student.sees('What each role does')
  await student.open('/student/dashboard')
  await student.isAt('/login')
})

test('registration confirms the email address, hides existing accounts and never offers a role', async () => {
  await student.open('/register')
  await student.submit()
  await student.sees('Full name is required')
  assert.equal(await student.page.$('main select, [name=role]'), null)

  // An address with an account gets the same answer here. Only its owner learns more, by email.
  await student.fill({ name: 'Priya Test', email: 'tpo@example.com' })
  await student.submit()
  await student.sees('Check your email')
  await mailbox.next('tpo@example.com', /already has an account/)

  await student.click('Use another address')
  await student.fill({ email: 'priya@example.com' })
  await student.submit()
  await student.sees('Check your email')
  const { path } = await mailbox.registrationLink('priya@example.com')

  await student.open(path)
  await student.fill({ password: 'password123', confirmPassword: 'different1' })
  await student.submit()
  await student.sees('Passwords do not match')
  assert.equal(await student.page.evaluate(() => location.search), '', 'the token is not in the address')
  await student.fill({ confirmPassword: 'password123' })
  await student.submit()
  await student.isAt('/login')
  await student.sees('Account created')

  await student.open(path)
  await student.fill({ password: 'password123', confirmPassword: 'password123' })
  await student.submit()
  await student.sees('This link is not valid')
  await student.click('Register again')
  await student.isAt('/register')
  await student.open('/login')
  await student.fill({ email: 'priya@example.com' })
})

test('wrong password shows an error, not an expired session', async () => {
  await student.fill({ password: 'wrongpass1' })
  await student.submit()
  await student.sees('Invalid email or password')
  assert.equal(await student.page.evaluate(() => document.body.innerText.includes('expired')), false)
})

test('student creates and updates a profile that survives a refresh', async () => {
  await student.login('priya@example.com')
  await student.isAt('/student/dashboard')
  await student.sees('You have not created a profile yet')

  await student.open('/student/profile')
  await student.fill({ rollNumber: 'b210001', branch: 'ECE', graduationYear: '1990', cgpa: '10.5', phoneNumber: '123' })
  await student.submit()
  await student.sees('Enter a year between 2000 and 2100')
  await student.sees('Phone number must contain 10 digits')

  await student.fill({ graduationYear: '2027', cgpa: '8.75', phoneNumber: '' })
  await student.submit()
  await student.sees('Profile created')
  await student.sees('B210001')

  await student.click('Edit profile')
  await student.fill({ cgpa: '9.1', phoneNumber: '9876543210' })
  await student.submit()
  await student.sees('Profile updated')
  await student.page.reload()
  await student.sees('9.10')
  await student.sees('Pending review')

  // The new details are optional, but the dashboard names what is missing.
  await student.open('/student/dashboard')
  await student.sees('Still needed: Degree, 10th percentage')

  await student.open('/student/profile')
  await student.click('Edit profile')
  await student.fill({
    degree: 'BTECH',
    tenthPercentage: '101',
    preDegreeQualification: 'DIPLOMA',
    activeBacklogs: '3',
    totalBacklogs: '1',
  })
  await student.submit()
  await student.sees('Enter a percentage from 0 to 100')
  await student.sees('Add the percentage for this qualification')
  await student.sees('Active backlogs cannot be more than total backlogs')
  await student.fill({ tenthPercentage: '91.5', preDegreePercentage: '88', activeBacklogs: '0' })
  await student.submit()
  await student.sees('Profile updated')
  await student.sees('Diploma percentage')
  await student.sees('88.00%')

  await student.open('/student/dashboard')
  await student.sees('100%')
})

test('students cannot open company or TPO pages', async () => {
  for (const path of ['/tpo/students', '/tpo/applications', '/company/applications']) {
    await student.open(path)
    await student.isAt('/unauthorized')
  }
})

test('an invalid token ends the session', async () => {
  await student.open('/student/dashboard')
  await student.sees('Profile completion')
  await student.page.evaluate(() => {
    const session = JSON.parse(sessionStorage.getItem('cpms.session'))
    sessionStorage.setItem('cpms.session', JSON.stringify({ ...session, token: `${session.token}x` }))
  })
  await student.page.reload()
  await student.isAt('/login')
  await student.sees('Your session has expired')
})

test('verified academic details are locked, the phone number is not', async () => {
  const tpo = await app.newUser()
  await tpo.login('tpo@example.com')
  await tpo.isAt('/tpo/dashboard')
  await tpo.open('/tpo/students?verification=PENDING')
  await tpo.click('Priya Test')
  await tpo.click('Verify')
  await tpo.sees('You confirm that you checked')
  await tpo.screenshot('verify-dialog')
  await tpo.click('Verify profile')
  await tpo.sees('Profile verified')

  await student.login('priya@example.com')
  await student.isAt('/student/dashboard')
  await student.open('/student/profile')
  await student.sees('Verified')
  await student.click('Edit profile')
  await student.sees('Locked after verification')
  const editable = await student.page.$$eval('main form :is(input, select)[name]', (fields) =>
    fields.filter((field) => !field.readOnly && !field.disabled).map((field) => field.name),
  )
  assert.deepEqual(editable, ['phoneNumber'])
  await student.fill({ phoneNumber: '9123456780' })
  await student.screenshot('profile-locked')
  await student.submit()
  await student.sees('Profile updated')
  await student.sees('9123456780')
})

test('logging out blocks protected pages', async () => {
  const tpo = await app.newUser()
  await tpo.login('tpo@example.com')
  await tpo.isAt('/tpo/dashboard')
  await tpo.open('/tpo/students')
  await tpo.search('b210001')
  await tpo.sees('Priya Test')
  await tpo.search('nobody')
  await tpo.sees('No matching students')
  await tpo.logOut()
  await tpo.isAt('/login')
  await tpo.open('/tpo/students')
  await tpo.isAt('/login')
})

test('a sleeping server is explained while it starts', async () => {
  const visitor = await app.newUser()
  await visitor.page.setRequestInterception(true)
  visitor.page.on('request', async (request) => {
    if (request.url().endsWith('/api/health')) await new Promise((done) => setTimeout(done, 5500))
    await request.continue()
  })
  await visitor.open('/')
  await visitor.sees('The server is starting')
  await visitor.doesNotSee('The server is starting')
})

test('no unexpected browser errors', () => assert.deepEqual(app.problems, []))
