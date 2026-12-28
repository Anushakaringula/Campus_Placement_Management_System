// CSV imports: the TPO imports students, they choose a password by email, and a company imports round results.
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { mkdtempSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { after, before, test } from 'node:test'
import { PASSWORD, launch } from './browser.mjs'
import { openMailbox } from './mailbox.mjs'

let app, mailbox, folder, tpo, company, isha, omkar
let jobId, roundPath

const HEAD = 'name,email,roll_number,branch,graduation_year,cgpa,degree\n'
const ISHA = '"Porter, Isha",isha.import@example.com,IMPORT1,CSE,2027,8.5,B.Tech\n'
const OMKAR = 'Omkar Import,omkar.import@example.com,import2,ECE,2027,8,\n'

const sql = (statement) =>
  execFileSync('psql', [
    ...['-q', '-v', 'ON_ERROR_STOP=1', '-h', '127.0.0.1', '-p', process.env.E2E_DB_PORT],
    ...['-U', 'placement_user', '-d', 'campus_placement', '-c', statement],
  ])

/** Chooses a file with this text and presses "Check file". */
const check = async (user, text) => {
  const path = join(folder, 'upload.csv')
  writeFileSync(path, text)
  await (await user.page.waitForSelector('input[type=file]')).uploadFile(path)
  await user.click('Check file')
}

/** Presses a download button and returns the text of the file. */
const download = async (user, button, address) => {
  const [response] = await Promise.all([
    user.page.waitForResponse((r) => r.request().method() !== 'OPTIONS' && r.url().endsWith(address)),
    user.click(button),
  ])
  assert.equal(response.status(), 200)
  return response.text()
}

before(async () => {
  folder = mkdtempSync(join(tmpdir(), 'imports-'))
  mailbox = await openMailbox(Number(process.env.E2E_SMTP_PORT))
  app = await launch()
  ;[tpo, company, isha, omkar] = await Promise.all(Array.from({ length: 4 }, () => app.newUser()))
})
after(async () => {
  await app.close()
  mailbox.close()
  rmSync(folder, { recursive: true })
})

test('the TPO sees every problem before anything is saved', async () => {
  await tpo.login('tpo@example.com')
  await tpo.isAt('/tpo/dashboard')
  await tpo.open('/tpo/students')
  await tpo.click('Import students')
  await tpo.isAt('/tpo/students/import')
  await tpo.click('Check file')
  await tpo.sees('Choose a CSV file')
  assert.match(await download(tpo, 'Template', '/template'), /^\uFEFF?name,email,roll_number/)

  await check(tpo, 'name,email\nA,a@example.com\n')
  await tpo.sees('Missing: roll_number, branch, graduation_year, cgpa')

  await check(tpo, `${HEAD}${ISHA}${OMKAR}Bad Row,bad.import@example.com,IMPORT3,XYZ,2027,12,\nTaken,TPO@example.com,IMPORT4,CSE,2027,8,\n`)
  await tpo.sees('Review and confirm')
  await tpo.sees('branch: Use one of')
  await tpo.sees('already exists. It stays as it is')
  await tpo.screenshot('import-preview')
  await tpo.filter('Filter by check', 'INVALID')
  await tpo.doesNotSee('Porter, Isha')
  const report = await download(tpo, 'Rows with problems', '/problems')
  assert.ok(report.includes('IMPORT3') && report.includes('IMPORT4') && !report.includes('IMPORT1'))
  await tpo.open('/tpo/students')
  await tpo.doesNotSee('Porter, Isha')
})

test('a change after the preview shows a new preview, and then the rest is imported', async () => {
  await tpo.open('/tpo/students/import')
  await check(tpo, `${HEAD}${ISHA}${OMKAR}Late,late.import@example.com,IMPORT5,CSE,2027,8,\n`)
  await tpo.sees('Import 3 students')
  await omkar.register('Late', 'late.import@example.com')
  await tpo.click('Import 3 students')
  await tpo.sees('Create accounts for 3 students?')
  await tpo.click('Save now')
  await tpo.sees('Check the new preview')
  await tpo.click('Import 2 students')
  await tpo.sees('Rows left out: 1.')
  await tpo.click('Save now')
  await tpo.sees('2 students imported')
  await tpo.screenshot('import-done')
  await tpo.click('Review the profiles')
  await tpo.sees('Porter, Isha')
  await tpo.sees('IMPORT2')
})

test('imported students choose their own password', async () => {
  for (const [user, email] of [[isha, 'isha.import@example.com'], [omkar, 'omkar.import@example.com']]) {
    await user.login(email)
    await user.sees('Invalid email or password')
    const { text } = await mailbox.next(email, /Your placement account was created/)
    assert.ok(text.includes('/forgot-password'))
    await user.open('/forgot-password')
    await user.fill({ email })
    await user.submit()
    await user.open((await mailbox.resetLink(email)).path)
    await user.fill({ password: PASSWORD, confirmPassword: PASSWORD })
    await user.submit()
    await user.isAt('/login')
    await user.login(email)
    await user.isAt('/student/dashboard')
  }
  await isha.open('/student/profile')
  await isha.sees('IMPORT1')
})

test('two of them become candidates of a round', async () => {
  for (const name of ['Porter, Isha', 'Omkar Import']) {
    await tpo.open('/tpo/students')
    await tpo.click(name)
    await tpo.click('Verify')
    await tpo.click('Verify profile')
    await tpo.sees('Profile verified')
  }
  await tpo.open('/tpo/companies/new')
  await tpo.fill({ representativeName: 'Rep', email: 'importer@example.com', password: PASSWORD, companyName: 'Importer Ltd' })
  await tpo.submit()
  await tpo.sees('Company account created')
  await company.login('importer@example.com')
  await company.isAt('/company/dashboard')
  await company.open('/company/jobs/new')
  await company.fill({ title: 'Parser', description: 'Work', location: 'Pune', salary: '900000', vacancies: '5', applicationDeadline: '2099-01-31' })
  await company.submit()
  await company.sees('Draft saved')
  await company.click('Publish')
  await company.click('Publish job')
  await company.sees('Job published')
  jobId = new URL(company.page.url()).pathname.split('/').pop()
  for (const user of [isha, omkar]) {
    await user.open(`/student/jobs/${jobId}`)
    await user.click('Apply')
    await user.click('Submit application')
    await user.sees('Application submitted')
  }
  for (const name of ['Porter, Isha', 'Omkar Import']) {
    await company.open(`/company/jobs/${jobId}/applicants`)
    await company.click(`Shortlist ${name}`)
    await company.click('Shortlist applicant')
    await company.sees('Applicant shortlisted')
  }
  await company.open(`/company/jobs/${jobId}/rounds/new`)
  await company.fill({ type: 'APTITUDE', name: 'Parser test', mandatory: 'true', mode: 'OFFLINE' })
  await company.fill({ venue: 'Lab', scheduledAt: '2099-02-10T10:00' })
  await company.submit()
  await company.sees('Round added')
  await company.click('Open Parser test')
  await company.click('Open and invite')
  await company.sees('Round opened')
  sql(`UPDATE recruitment_rounds SET scheduled_at = date_trunc('minute', now() AT TIME ZONE 'Asia/Kolkata') - interval '5 minutes'
       WHERE name = 'Parser test'`)
})

test('the company imports the results from its template', async () => {
  await company.open(`/company/jobs/${jobId}/rounds`)
  const link = await company.page.waitForFunction(
    (start) => [...document.querySelectorAll('main a')].map((a) => a.getAttribute('href')).find((h) => h.startsWith(start) && /\d$/.test(h)),
    {},
    `/company/jobs/${jobId}/rounds/`,
  )
  roundPath = await link.jsonValue()
  await company.open(roundPath)
  await company.click('Import results')
  await company.isAt(`${roundPath}/import`)
  await company.sees('Import results of Parser test')
  const template = await download(company, 'Template', '/template')
  assert.ok(template.includes('IMPORT1,"Porter, Isha",,,') && template.includes('IMPORT2,Omkar Import,,,'))

  await check(company, template.replace('Isha",,,', 'Isha",ABSENT,PASSED,').replace('Import,,,', 'Import,ABSENT,,'))
  await company.sees('An absent candidate cannot have a result')
  await company.sees('Nothing is saved until all rows are right')

  await check(company, template.replace('Isha",,,', 'Isha",PRESENT,PASSED,Quick').replace('Import,,,', 'Import,ABSENT,,'))
  await company.sees('Save 2 results')
  await company.screenshot('import-results')
  await company.click('Save 2 results')
  await company.sees('Students are not told')
  await company.click('Save now')
  await company.sees('They are not published yet')
  await company.isAt(roundPath)
  await company.sees('Publish results')
  assert.deepEqual(
    await company.page.$$eval('select[aria-label^="Result of"]', (all) => all.map((one) => one.value).sort()),
    ['ABSENT', 'PASSED'],
  )
  await isha.open('/student/applications')
  await isha.doesNotSee('Passed')
})

test('other roles are kept out and phones can use the pages', async () => {
  await company.open('/tpo/students/import')
  await company.isAt('/unauthorized')
  await isha.open(`${roundPath}/import`)
  await isha.isAt('/unauthorized')
  assert.equal(await tpo.overflowsOnMobile('/tpo/students/import'), false)
  assert.equal(await company.overflowsOnMobile(`${roundPath}/import`), false)
})

test('no page logged an error', () => assert.deepEqual(app.problems, []))
