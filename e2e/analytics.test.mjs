// Analytics and CSV reports. The database already has records of other tests, so this one looks at its own company.
import assert from 'node:assert/strict'
import { after, before, test } from 'node:test'
import { launch } from './browser.mjs'

let app, tpo, metrics, ana, ben
let companyId, jobId

before(async () => {
  app = await launch()
  ;[tpo, metrics, ana, ben] = await Promise.all(Array.from({ length: 4 }, () => app.newUser()))
})
after(() => app.close())

const newStudent = async (user, name, email, rollNumber) => {
  await user.register(name, email)
  await user.login(email)
  await user.isAt('/student/dashboard')
  await user.open('/student/profile')
  await user.fill({ rollNumber, branch: 'MME', graduationYear: '2031', cgpa: '9' })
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
}

/** Presses the button of a report and returns the text of the file. */
const download = async (user, name) => {
  const [response] = await Promise.all([
    user.page.waitForResponse((r) => r.request().method() !== 'OPTIONS' && r.url().includes('/reports/')),
    user.click(`Download ${name} as CSV`),
  ])
  assert.equal(response.status(), 200)
  return response.text()
}

test('two students apply, and one accepts an offer', async () => {
  await tpo.login('tpo@example.com')
  await tpo.isAt('/tpo/dashboard')
  await tpo.open('/tpo/companies/new')
  await tpo.fill({ representativeName: 'Rep', email: 'metrics@example.com', password: 'password123', companyName: 'Metrics Ltd' })
  await tpo.submit()
  await tpo.sees('Company account created')
  await metrics.login('metrics@example.com')
  await metrics.isAt('/company/dashboard')

  await metrics.open('/company/analytics')
  await metrics.sees('You have no published job yet.')
  await metrics.sees('Selection rate')

  await metrics.open('/company/jobs/new')
  await metrics.fill({ title: 'Data Analyst', description: 'Work', location: 'Pune', salary: '900000', vacancies: '5', applicationDeadline: '2099-01-31' })
  await metrics.submit()
  await metrics.sees('Draft saved')
  await metrics.click('Publish')
  await metrics.click('Publish job')
  await metrics.sees('Job published')
  jobId = new URL(metrics.page.url()).pathname.split('/').pop()

  await newStudent(ana, 'Ana Lytics', 'ana@example.com', 'METRIC1')
  await newStudent(ben, 'Ben Chart', 'ben.chart@example.com', 'METRIC2')

  await metrics.open(`/company/jobs/${jobId}/applicants`)
  await metrics.click('Shortlist Ana Lytics')
  await metrics.click('Shortlist applicant')
  await metrics.sees('Applicant shortlisted')
  await metrics.click('Select Ana Lytics')
  await metrics.click('Select applicant')
  await metrics.sees('Applicant selected')
  await metrics.click('Release offer to Ana Lytics')
  await metrics.fill({ employmentType: 'FULL_TIME', joiningDate: '2099-07-01', acceptanceDeadline: '2099-03-01T17:30' })
  await metrics.submit()
  await metrics.sees('Offer released')
  await ana.open('/student/offers')
  await (await ana.page.waitForSelector('main a[href^="/student/offers/"]')).click()
  await ana.click('Accept offer')
  await ana.click('Accept this offer')
  await ana.sees('Offer accepted')
})

test('the TPO sees the numbers, filters them and downloads the same ones', async () => {
  await tpo.open('/tpo/analytics')
  await tpo.sees('Recruitment funnel')
  await (await tpo.page.waitForSelector('main summary')).click()
  await tpo.sees('were selected by at least one company')
  await tpo.screenshot('analytics-all')

  const option = await tpo.page.waitForFunction(() =>
    [...document.querySelectorAll('select[aria-label="Filter by company"] option')].find((o) => o.text === 'Metrics Ltd')?.value,
  )
  companyId = await option.jsonValue()
  await tpo.filter('Filter by company', companyId)
  await tpo.sees('50.0% of the stage before')
  await tpo.filter('Filter by batch', '2031')
  await tpo.filter('Filter by branch', 'MME')
  await tpo.sees('₹9,00,000')
  await tpo.page.waitForFunction(() => {
    const row = [...document.querySelectorAll('[aria-label="Branches table"] tbody tr')]
    return row.length === 1 && row[0].innerText.includes('MME') && row[0].innerText.includes('50%')
  })
  assert.ok(tpo.page.url().includes('graduationYear=2031'))
  await tpo.page.evaluate(() => document.querySelector('main canvas').scrollIntoView())
  await tpo.screenshot('analytics-charts')
  await tpo.page.evaluate(() => document.querySelectorAll('main canvas')[2].scrollIntoView())
  await tpo.screenshot('analytics-trend')

  const offers = await download(tpo, 'Offers')
  assert.ok(offers.includes('METRIC1') && offers.includes('900000.00'))
  assert.equal(offers.trim().split('\n').length, 2)
  const unplaced = await download(tpo, 'Unplaced students')
  assert.ok(unplaced.includes('METRIC2') && !unplaced.includes('METRIC1'))

  await tpo.filterDate('From date', '2099-01-01')
  await tpo.sees('No applications match the filters.')
  await tpo.click('Clear filters')
  await tpo.doesNotSee('No applications match the filters.')
})

test('the tooltip of a chart shows its numbers', async () => {
  const canvas = await tpo.page.waitForSelector('main canvas')
  await canvas.scrollIntoView()
  const box = await canvas.boundingBox()
  await tpo.page.mouse.move(box.x + box.width / 2, box.y + 30)
  await tpo.screenshot('analytics-tooltip')
})

test('the company sees its own jobs only', async () => {
  await metrics.open('/company/analytics')
  await metrics.sees('Data Analyst')
  await metrics.sees('No rounds')
  await metrics.sees('No results are published yet.')
  await metrics.screenshot('analytics-company')
  const file = await download(metrics, 'Applications')
  assert.equal(file.trim().split('\n').length, 3)
  assert.ok(file.includes('METRIC1') && file.includes('METRIC2'))
  await metrics.open('/tpo/analytics')
  await metrics.isAt('/unauthorized')
})

test('the pages work on a phone', async () => {
  assert.equal(await tpo.overflowsOnMobile('/tpo/analytics'), false)
  assert.equal(await metrics.overflowsOnMobile('/company/analytics'), false)
})

test('no page logged an error', () => assert.deepEqual(app.problems, []))
