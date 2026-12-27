// Password recovery: request a link, read the email, choose a new password.
import assert from 'node:assert/strict'
import { after, before, test } from 'node:test'
import { launch } from './browser.mjs'
import { openMailbox } from './mailbox.mjs'

let app, mailbox, owner, elsewhere
const EMAIL = 'forgetful@example.com'
const NEW_PASSWORD = 'better-password1'
let usedLink

before(async () => {
  app = await launch()
  mailbox = await openMailbox(Number(process.env.E2E_SMTP_PORT))
  ;[owner, elsewhere] = await Promise.all([app.newUser(), app.newUser()])
  await owner.register('Forgetful Student', EMAIL)
  await elsewhere.login(EMAIL)
  await elsewhere.isAt('/student/dashboard')
})
after(async () => {
  mailbox?.close()
  await app.close()
})

const requestLink = async (user, email) => {
  await user.open('/forgot-password')
  await user.fill({ email })
  await user.submit()
  await user.sees('Check your email')
}

test('the login page leads to the request form and back', async () => {
  await owner.open('/login')
  await owner.screenshot('login')
  await owner.click('Forgot password?')
  await owner.isAt('/forgot-password')
  await owner.submit()
  await owner.sees('Email is required')
  await owner.click('Back to login')
  await owner.isAt('/login')
})

test('known and unknown emails get the same answer', async () => {
  const answer = () => owner.page.$eval('[role=status]', (el) => el.innerText)
  await requestLink(owner, 'nobody@example.com')
  const unknown = await answer()
  await requestLink(owner, EMAIL)
  assert.equal(await answer(), unknown)
  await owner.screenshot('forgot-password-sent')
})

test('the link opens a form and its token leaves the address bar', async () => {
  const link = await mailbox.resetLink(EMAIL)
  assert.equal(link.origin, process.env.E2E_URL)
  // Notification emails from earlier files can arrive here too, so look only for this address.
  assert.equal(mailbox.messages.some(({ to }) => to === 'nobody@example.com'), false, 'no email for the unknown address')
  usedLink = link.path

  const requests = []
  owner.page.on('request', (request) => requests.push({ url: request.url(), referer: request.headers().referer ?? '' }))
  await owner.open(link.path)
  await owner.sees('Choose a new password')
  await owner.page.waitForFunction(() => location.search === '')
  // Only the page itself was requested with the token. Nothing passed it on.
  const token = link.path.split('token=')[1]
  assert.equal(requests.filter(({ url }) => url.includes(token)).length, 1)
  assert.equal(requests.filter(({ referer }) => referer.includes(token)).length, 0)
  assert.ok(requests.every(({ url }) => url.startsWith(process.env.E2E_URL) || url.startsWith(process.env.E2E_API)))
})

test('the new password is checked and can be shown', async () => {
  await owner.fill({ password: 'short', confirmPassword: 'different' })
  await owner.submit()
  await owner.sees('Password must be 8 to 64 characters')
  await owner.sees('Passwords do not match')

  const type = () => owner.page.$eval('[name=password]', (el) => el.type)
  assert.equal(await type(), 'password')
  await owner.click('Show new password')
  assert.equal(await type(), 'text')
  await owner.screenshot('reset-password')
})

test('changing the password leads to login, where only the new one works', async () => {
  await owner.fill({ password: NEW_PASSWORD, confirmPassword: NEW_PASSWORD })
  await owner.submit()
  await owner.isAt('/login')
  await owner.sees('Password changed')

  await owner.fill({ email: EMAIL, password: 'password123' })
  await owner.submit()
  await owner.sees('Invalid email or password')
  await owner.fill({ password: NEW_PASSWORD })
  await owner.submit()
  await owner.isAt('/student/dashboard')
})

test('a session on another device ends', async () => {
  await elsewhere.page.reload()
  await elsewhere.isAt('/login')
  await elsewhere.sees('Your session has expired')
})

test('used, wrong and missing links offer a new one', async () => {
  for (const [path, message] of [[usedLink, 'already been used'], ['/reset-password?token=wrong', 'not valid']]) {
    await elsewhere.open(path)
    await elsewhere.fill({ password: NEW_PASSWORD, confirmPassword: NEW_PASSWORD })
    await elsewhere.submit()
    await elsewhere.sees(message)
  }
  await elsewhere.screenshot('reset-link-invalid')
  await elsewhere.open('/reset-password')
  await elsewhere.sees('This page needs the link from an email')
  await elsewhere.click('Request a new link')
  await elsewhere.isAt('/forgot-password')
})

test('a company can reset its password, even in a browser where someone is signed in', async () => {
  const tpo = await app.newUser()
  await tpo.login('tpo@example.com')
  await tpo.isAt('/tpo/dashboard')
  await tpo.open('/tpo/companies/new')
  await tpo.fill({ representativeName: 'Rep', email: 'globex-reset@example.com', password: 'password123', companyName: 'Reset Systems' })
  await tpo.submit()
  await tpo.sees('Company account created')

  await requestLink(elsewhere, 'globex-reset@example.com')
  await tpo.open((await mailbox.resetLink('globex-reset@example.com')).path)
  await tpo.fill({ password: NEW_PASSWORD, confirmPassword: NEW_PASSWORD })
  await tpo.submit()
  await tpo.isAt('/login')
  await tpo.fill({ email: 'globex-reset@example.com', password: NEW_PASSWORD })
  await tpo.submit()
  await tpo.isAt('/company/dashboard')
})

test('the pages fit a phone', async () => {
  for (const path of ['/login', '/forgot-password', '/reset-password?token=x']) {
    assert.equal(await elsewhere.overflowsOnMobile(path), false, path)
  }
})

test('no unexpected browser errors', () => assert.deepEqual(app.problems, []))
