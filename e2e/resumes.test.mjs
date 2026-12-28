// Resumes: upload, versions, the default, applying with one, and reading it as student, company and TPO.
import assert from 'node:assert/strict'
import { existsSync, mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { after, before, test } from 'node:test'
import { PASSWORD, launch } from './browser.mjs'

let app, tpo, company, student, jobPath, applicationPath
const folder = mkdtempSync(join(tmpdir(), 'resumes-test-'))

const pdf = (text) => `%PDF-1.7\n1 0 obj\n<< /Type /Catalog >>\nendobj\n% ${text}\ntrailer\n<< /Root 1 0 R >>\n%%EOF\n`

function file(name, content) {
  const path = join(folder, name)
  writeFileSync(path, content)
  return path
}

const choose = async (path) => (await student.page.waitForSelector('input[type=file]')).uploadFile(path)
const rows = () => student.page.$$eval('section[aria-label="Version history"] li', (all) => all.map((el) => el.innerText))
const storedFiles = () => readdirSync(join(process.env.E2E_STORAGE, 'resumes')).length

/** Clicks Download and returns the content of the file that the browser saved. */
async function download(user, button, name) {
  const target = mkdtempSync(join(folder, 'download-'))
  const session = await user.page.createCDPSession()
  const contextId = user.page.browserContext().id
  await session.send('Browser.setDownloadBehavior', { behavior: 'allow', browserContextId: contextId, downloadPath: target })
  await user.click(button)
  for (let i = 0; i < 80 && !existsSync(join(target, name)); i++) await new Promise((done) => setTimeout(done, 100))
  return readFileSync(join(target, name), 'utf8')
}

/** Opens the preview and reads the file that its frame shows. */
async function preview(user, button) {
  await user.click(button)
  const frame = await user.page.waitForSelector('dialog[open] iframe[src^="blob:"]')
  const result = await frame.evaluate(async (el) => {
    const shown = window.createdFiles[el.src]
    return { type: shown.type, text: await shown.text() }
  })
  await user.click('Close preview')
  await user.page.waitForFunction(() => !document.querySelector('dialog[open]'))
  return result
}

before(async () => {
  app = await launch()
  ;[tpo, company, student] = await Promise.all([app.newUser(), app.newUser(), app.newUser()])

  await tpo.login('tpo@example.com')
  await tpo.isAt('/tpo/dashboard')
  await tpo.open('/tpo/companies/new')
  await tpo.fill({
    representativeName: 'Resume Rep',
    email: 'resume.company@example.com',
    password: PASSWORD,
    companyName: 'Resume Co',
  })
  await tpo.submit()
  await tpo.sees('Company account created')

  await company.login('resume.company@example.com')
  await company.isAt('/company/dashboard')
  await company.open('/company/jobs/new')
  await company.fill({
    title: 'Resume Engineer',
    description: 'Read resumes',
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

  await student.register('Resume Student', 'resume.student@example.com')
  await student.login('resume.student@example.com')
  await student.isAt('/student/dashboard')
})
after(async () => {
  await app.close()
  rmSync(folder, { recursive: true })
})

test('a profile is needed before the first upload', async () => {
  await student.click('My resumes')
  await student.isAt('/student/resumes')
  await student.sees('No resumes yet')
  await choose(file('early.pdf', pdf('early')))
  await student.submit()
  await student.sees('Create your student profile before adding resumes')

  await student.open('/student/profile')
  await student.fill({ rollNumber: 'RESUME01', branch: 'CSE', graduationYear: '2027', cgpa: '9' })
  await student.submit()
  await student.sees('Profile created')
  await tpo.open('/tpo/students')
  await tpo.click('Resume Student')
  await tpo.click('Verify')
  await tpo.click('Verify profile')
  await tpo.sees('Profile verified')
})

test('wrong files are refused before and after the upload', async () => {
  await student.open('/student/resumes')
  await student.sees('No resumes yet')
  await student.submit()
  await student.sees('Choose a PDF file')
  await choose(file('cv.docx', 'text'))
  await student.sees('Choose a PDF file')
  await choose(file('large.pdf', Buffer.alloc(5 * 1024 * 1024 + 1)))
  await student.sees('The file must be 5 MB or smaller')
  // Only the server looks inside.
  await choose(file('fake.pdf', '<script>alert(1)</script>'))
  await student.submit()
  await student.sees('This is not a PDF file')
  await student.screenshot('resume-invalid')
})

test('uploads show their progress and become versions', async () => {
  // Slow enough to see the progress bar.
  const session = await student.page.createCDPSession()
  await session.send('Network.enable')
  await session.send('Network.emulateNetworkConditions', {
    offline: false, latency: 0, downloadThroughput: -1, uploadThroughput: 400_000,
  })
  await choose(file('first.pdf', pdf('first '.repeat(80_000))))
  await student.submit()
  await student.page.waitForSelector('[role=progressbar]')
  await student.screenshot('resume-progress')
  await student.sees('Version 1 uploaded')
  await session.send('Network.emulateNetworkConditions', {
    offline: false, latency: 0, downloadThroughput: -1, uploadThroughput: -1,
  })
  await student.sees('first.pdf')

  await choose(file('second.pdf', pdf('second')))
  await student.submit()
  await student.sees('Version 2 uploaded')
  await student.sees('second.pdf')
  await choose(file('third.pdf', pdf('third')))
  await student.page.click('input[name=makeDefault]')
  await student.submit()
  await student.sees('Version 3 uploaded')
  await student.page.waitForFunction(() => document.querySelectorAll('section[aria-label="Version history"] li').length === 3)

  const [third, second, first] = await rows()
  assert.match(third, /Version 3\s+Default[\s\S]*third\.pdf/)
  assert.doesNotMatch(second, /Version 2\s+Default/)
  assert.match(first, /Version 1[\s\S]*KB/)
  await student.screenshot('resume-history')

  await choose(file('copy.pdf', pdf('second')))
  await student.submit()
  await student.sees('You already have this file. It is version 2')
})

test('the default can change, and an unused version can be deleted', async () => {
  await student.click('Make version 2 the default')
  await student.sees('Version 2 is now your default')
  await student.page.waitForFunction(() => !document.querySelector('[aria-label="Make version 2 the default"]'))
  await student.click('Delete version 3')
  await student.sees('third.pdf will be deleted for good.')
  await student.click('Delete resume')
  await student.sees('Resume deleted')
  await student.page.waitForFunction(() => document.querySelectorAll('section[aria-label="Version history"] li').length === 2)
  for (let i = 0; i < 80 && storedFiles() > 2; i++) await new Promise((done) => setTimeout(done, 100))
  assert.equal(storedFiles(), 2)
})

test('the student can preview and download', async () => {
  assert.deepEqual(await preview(student, 'Preview version 2'), { type: 'application/pdf', text: pdf('second') })
  assert.equal(await download(student, 'Download version 2', 'second.pdf'), pdf('second'))
})

test('the default is chosen when applying, and the submitted version is kept', async () => {
  await student.open(jobPath)
  await student.page.waitForSelector('select[name=resume]')
  const chosen = () => student.page.$eval('select[name=resume]', (el) => el.selectedOptions[0].text)
  assert.equal(await chosen(), 'Version 2: second.pdf (default)')
  await student.screenshot('resume-apply')
  await student.choose('resume', 'Version 1: first.pdf')
  await student.click('Apply')
  await student.click('Submit application')
  await student.sees('Application submitted')

  await student.click('View application')
  await student.sees('Version 1: first.pdf')
  assert.equal((await preview(student, 'Preview version 1')).text, pdf('first '.repeat(80_000)))

  await student.open('/student/resumes')
  await student.sees('Submitted with 1 application, so it cannot be deleted')
  assert.equal(await student.page.$('[aria-label="Delete version 1"]'), null)
})

test('the company and the TPO read exactly that version', async () => {
  await company.open('/company/applications')
  await company.sees('Resume Student')
  const name = 'RESUME01-resume.pdf'
  assert.equal(await download(company, 'Download resume of Resume Student', name), pdf('first '.repeat(80_000)))
  await company.click('Resume Student')
  await company.sees('Back to all applicants')
  applicationPath = new URL(company.page.url()).pathname
  assert.equal((await preview(company, 'Preview resume of Resume Student')).text, pdf('first '.repeat(80_000)))
  assert.equal((await company.page.content()).includes('first.pdf'), false)

  await tpo.open(applicationPath.replace('/company/', '/tpo/'))
  assert.equal((await preview(tpo, 'Preview resume of Resume Student')).type, 'application/pdf')
})

test('a missing file shows a clear error', async () => {
  rmSync(join(process.env.E2E_STORAGE, 'resumes'), { recursive: true })
  await tpo.click('Preview resume of Resume Student')
  await tpo.sees('The file of this resume is missing')
  await tpo.sees('Try again')
  await tpo.click('Close preview')
  await tpo.click('Download resume of Resume Student')
  await tpo.sees('The file of this resume is missing')
})

test('the audit log shows uploads without file names', async () => {
  await tpo.open('/tpo/audit-logs?resourceType=RESUME')
  await tpo.sees('Resume uploaded')
  await tpo.sees('Resume deleted')
  await tpo.click('Resume uploaded')
  await tpo.sees('File size')
  assert.equal((await tpo.page.content()).includes('.pdf'), false)
})

test('the pages fit a phone screen', async () => {
  assert.equal(await student.overflowsOnMobile('/student/resumes'), false)
  assert.equal(await company.overflowsOnMobile(applicationPath), false)
})

test('no unexpected browser errors', () => assert.deepEqual(app.problems, []))
