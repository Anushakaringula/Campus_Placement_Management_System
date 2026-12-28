// Audit log: actions appear for the TPO, can be filtered, sorted and opened, and hide private values.
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { after, before, test } from 'node:test'
import { PASSWORD, launch } from './browser.mjs'

let app, tpo, company

const sql = (statement) =>
  execFileSync('psql', [
    ...['-q', '-v', 'ON_ERROR_STOP=1', '-h', '127.0.0.1', '-p', process.env.E2E_DB_PORT],
    ...['-U', 'placement_user', '-d', 'campus_placement', '-c', statement],
  ])

const rows = () => tpo.page.$$eval('tbody tr', (all) => all.map((row) => row.innerText))
const addressHas = (text) => tpo.page.waitForFunction((t) => location.search.includes(t), {}, text)

before(async () => {
  app = await launch()
  ;[tpo, company] = await Promise.all([app.newUser(), app.newUser()])

  await tpo.login('tpo@example.com')
  await tpo.isAt('/tpo/dashboard')
  await tpo.open('/tpo/companies/new')
  await tpo.fill({ representativeName: 'Audit Rep', email: 'audit@example.com', password: PASSWORD, companyName: 'Audit Co' })
  await tpo.submit()
  await tpo.sees('Company account created')

  await company.login('audit@example.com')
  await company.isAt('/company/dashboard')
  await company.open('/company/jobs/new')
  await company.fill({
    title: 'SDE',
    description: 'Build APIs',
    location: 'Hyderabad',
    salary: '900000',
    vacancies: '5',
    applicationDeadline: '2099-01-31',
  })
  await company.submit()
  await company.sees('Draft saved')
  await company.click('Edit')
  await company.fill({ salary: '950000' })
  await company.submit()
  await company.sees('Draft updated')
  await company.click('Publish')
  await company.click('Publish job')
  await company.sees('Job published')
})
after(() => app.close())

test('the newest actions come first, and search finds a company', async () => {
  await tpo.click('Audit log')
  await tpo.isAt('/tpo/audit-logs')
  await tpo.search('audit co')
  await tpo.sees('4 of 4 shown')
  const [first, , , last] = await rows()
  assert.match(first, /Job published[\s\S]*SDE \(Audit Co\)[\s\S]*Audit Rep[\s\S]*Company/)
  assert.match(last, /Company account created[\s\S]*Placement Office/)
  await tpo.screenshot('audit-list')
})

test('filters and sorting combine, and the action list follows the record type', async () => {
  await tpo.filter('Sort by', 'OLDEST')
  await addressHas('sort=OLDEST')
  await tpo.filter('Filter by record type', 'JOB')
  await tpo.sees('3 of 3 shown')
  assert.match((await rows())[0], /Job created/)
  const options = await tpo.page.$$eval('select[aria-label="Filter by action"] option', (all) => all.map((o) => o.value))
  assert.deepEqual(options, ['', 'JOB_CREATED', 'JOB_UPDATED', 'JOB_PUBLISHED', 'JOB_CLOSED', 'JOB_VACANCIES_CHANGED', 'JOB_ROUNDS_REORDERED'])

  await tpo.filter('Filter by action', 'JOB_UPDATED')
  await tpo.sees('1 of 1 shown')
  // Another record type cannot have this action, so the action filter is cleared.
  await tpo.filter('Filter by record type', 'COMPANY')
  await tpo.sees('Company account created')
  await tpo.filter('Filter by role', 'STUDENT')
  await tpo.sees('No matching records')
  await tpo.click('Clear filters')
  await tpo.sees('Job published')
  assert.equal(await tpo.page.$eval('input[type=search]', (input) => input.value), '')
})

test('a record shows what changed, and going back keeps the filters', async () => {
  await tpo.filter('Filter by action', 'JOB_UPDATED')
  await addressHas('action=JOB_UPDATED')
  await tpo.search('audit co')
  await tpo.sees('1 of 1 shown')
  await tpo.click('Job updated')
  await tpo.sees('What changed')
  await tpo.sees('₹9,00,000 per year')
  await tpo.sees('₹9,50,000 per year')
  await tpo.sees('Audit Rep (Company)')
  assert.equal((await rows()).length, 1)
  await tpo.screenshot('audit-details')

  await tpo.click('Back to audit log')
  await tpo.sees('1 of 1 shown')
  assert.equal(await tpo.page.$eval('select[aria-label="Filter by action"]', (select) => select.value), 'JOB_UPDATED')

  await tpo.click('Job updated')
  await tpo.click('Full history of this record')
  await tpo.sees('Showing the history of one record: job number')
  await tpo.sees('3 of 3 shown')
})

test('a new account shows its details but never the password', async () => {
  await tpo.open('/tpo/audit-logs?action=COMPANY_CREATED&search=audit+co')
  await tpo.click('Company account created')
  await tpo.sees('Created with')
  await tpo.sees('audit@example.com')
  assert.equal((await tpo.page.content()).includes(PASSWORD), false)
  await tpo.click('Audit Co')
  await tpo.sees('Company details')
})

test('date range and pages', async () => {
  sql(`INSERT INTO audit_logs (occurred_at, actor_id, actor_name, actor_role, action, resource_type, resource_id,
         resource_label, new_state)
       SELECT timestamp '2020-05-01 23:50' + i * interval '1 minute', 1, 'Old Officer', 'TPO', 'SLOT_CREATED', 'SLOT', i,
         'old slot ' || i, '{"status": "AVAILABLE"}' FROM generate_series(1, 45) i`)
  await tpo.open('/tpo/audit-logs')
  await tpo.filterDate('To date', '2020-05-02')
  await tpo.sees('20 of 45 shown')
  await tpo.sees('Page 1 of 3')
  await tpo.click('Next')
  await tpo.sees('Page 2 of 3')
  await tpo.click('Next')
  await tpo.sees('5 of 45 shown')
  await tpo.sees('old slot 1')

  // Changing a filter goes back to the first page.
  await tpo.filterDate('To date', '2020-05-01')
  await tpo.sees('9 of 9 shown')
  await tpo.filterDate('From date', '2020-05-02')
  await tpo.sees('The start date cannot be after the end date')
  await tpo.click('Clear filters')
  await tpo.sees('Page 1 of')
})

test('other roles have no audit log', async () => {
  await company.open('/tpo/audit-logs')
  await company.isAt('/unauthorized')
})

test('the pages fit a phone screen', async () => {
  assert.equal(await tpo.overflowsOnMobile('/tpo/audit-logs'), false)
  await tpo.open('/tpo/audit-logs?action=JOB_UPDATED&search=audit+co')
  await tpo.click('Job updated')
  await tpo.sees('What changed')
  assert.equal(await tpo.overflowsOnMobile(new URL(tpo.page.url()).pathname), false)
})

test('no unexpected browser errors', () => assert.deepEqual(app.problems, []))
