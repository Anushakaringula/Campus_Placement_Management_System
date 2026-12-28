// Job eligibility rules: the company sets them, the student sees a breakdown, adds the
// missing details, waits for a new review and then applies.
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { after, before, test } from 'node:test'
import { launch } from './browser.mjs'

let app, tpo, company, nila
let strictJob, openJob

const sql = (statement) =>
  execFileSync('psql', [
    ...['-q', '-v', 'ON_ERROR_STOP=1', '-h', '127.0.0.1', '-p', process.env.E2E_DB_PORT],
    ...['-U', 'placement_user', '-d', 'campus_placement', '-c', statement],
  ])

const verify = async () => {
  await tpo.open('/tpo/students')
  await tpo.click('Nila Test')
  await tpo.click('Verify')
  await tpo.click('Verify profile')
  await tpo.sees('Profile verified')
}

/** A real click moves the focus, which adds a skill that was typed but not added. submit() does not. */
const clickSubmit = (user) => user.page.click('main button[type=submit]')

/** `fillRules` fills the optional part of the form. */
const publish = async (title, fillRules) => {
  await company.open('/company/jobs/new')
  await company.fill({
    title,
    description: 'Build APIs',
    location: 'Hyderabad',
    salary: '900000',
    vacancies: '5',
    applicationDeadline: '2099-01-31',
  })
  await fillRules()
  await clickSubmit(company)
  await company.sees('Draft saved')
  await company.click('Publish')
  await company.click('Publish job')
  await company.sees('Job published')
  return new URL(company.page.url()).pathname.split('/').pop()
}

before(async () => {
  app = await launch()
  ;[tpo, company, nila] = await Promise.all(Array.from({ length: 3 }, () => app.newUser()))

  await tpo.login('tpo@example.com')
  await tpo.isAt('/tpo/dashboard')
  await tpo.open('/tpo/companies/new')
  await tpo.fill({
    representativeName: 'Rules Rep',
    email: 'rules@example.com',
    password: 'password123',
    companyName: 'Rules Inc',
  })
  await tpo.submit()
  await tpo.sees('Company account created')
  await company.login('rules@example.com')
  await company.isAt('/company/dashboard')

  // A student from before migration 004: verified, with none of the new details.
  await nila.register('Nila Test', 'nila.rules@example.com')
  await nila.login('nila.rules@example.com')
  await nila.isAt('/student/dashboard')
  await nila.open('/student/profile')
  await nila.fill({ rollNumber: 'RULES01', branch: 'ECE', graduationYear: '2027', cgpa: '8.8' })
  await nila.submit()
  await nila.sees('Profile created')
  await verify()
})
after(() => app.close())

test('company chooses several branches, years and skills, and can edit them', async () => {
  strictJob = await publish('Strict Job', async () => {
    await company.toggle('eligibleBranches', 'CSE', 'ECE')
    await company.toggle('graduationYears', '2027', '2028')
    await company.fill({
      minimumTenthPercentage: '80',
      minimumPreDegreePercentage: '75',
      maximumActiveBacklogs: '0',
      requiredSkills: 'java',
    })
    await company.page.keyboard.press('Enter')
    // Typed but not added: saving must not lose it.
    await company.fill({ requiredSkills: 'SQL' })
  })
  for (const text of ['CSE, ECE', '2027, 2028', '80%', '75%', 'Java, SQL', 'None']) await company.sees(text)
  await company.screenshot('eligibility-company-job')

  await company.open('/company/jobs/new')
  await company.fill({ title: 'Draft to edit' })
  await company.toggle('eligibleBranches', 'MECH', 'CIVIL')
  await company.submit()
  await company.sees('CIVIL, MECH')
  await company.click('Edit')
  await company.toggle('eligibleBranches', 'MECH')
  await company.submit()
  await company.sees('Draft updated')
  await company.doesNotSee('CIVIL, MECH')
  await company.sees('CIVIL')
})

test('missing details matter only for jobs that ask for them', async () => {
  openJob = await publish('Open Job', async () => {})
  await nila.open(`/student/jobs/${openJob}`)
  await nila.sees('You meet the requirements')

  await nila.open(`/student/jobs/${strictJob}`)
  await nila.sees('This job needs your 10th percentage. Add it to your profile')
  await nila.sees('Required: At least 80.00%')
  await nila.sees('Yours: Not provided')
  await nila.sees('3 of 7 requirements met')
  assert.equal(await nila.hasButton('Apply'), false)
  await nila.screenshot('eligibility-breakdown-missing')
  await nila.click('Add missing details')
  await nila.isAt('/student/profile')
})

test('skills change without a new review', async () => {
  await nila.click('Edit skills')
  await nila.fill({ skills: 'java' })
  await nila.click('Add')
  await nila.fill({ skills: 'SQL' })
  await nila.screenshot('eligibility-skills')
  await clickSubmit(nila)
  await nila.sees('Skills updated')
  await nila.sees('The placement office does not verify them')
  await nila.page.reload()
  await nila.sees('SQL')
  await nila.sees('Reviewed on')
})

test('adding details to a verified profile warns first and then blocks applying', async () => {
  await nila.click('Edit profile')
  await nila.sees('cannot apply for jobs until it is verified again')
  await nila.fill({ phoneNumber: '9000000001' })
  assert.equal(await nila.hasButton('Save changes'), true)
  await nila.fill({
    tenthPercentage: '91.5',
    preDegreeQualification: 'PUC',
    preDegreePercentage: '88',
    activeBacklogs: '0',
    totalBacklogs: '1',
  })
  await nila.screenshot('eligibility-profile-form')
  await nila.click('Save and send for review')
  await nila.sees('Profile sent for review')
  await nila.sees('Pending review')

  await nila.open(`/student/jobs/${openJob}`)
  await nila.sees('Verification needed')
  assert.equal(await nila.hasButton('Apply'), false)
})

test('TPO reviews the new details, and skills are marked as self-declared', async () => {
  await tpo.open('/tpo/students')
  await tpo.click('Nila Test')
  await tpo.sees('PUC percentage')
  await tpo.sees('88.00%')
  await tpo.sees('They are not part of your review')
  await tpo.screenshot('eligibility-tpo-review')
  await verify()

  await nila.open(`/student/jobs/${strictJob}`)
  await nila.sees('7 of 7 requirements met')
  await nila.screenshot('eligibility-breakdown-met')
  await nila.click('Apply')
  await nila.click('Submit application')
  await nila.sees('Application submitted')

  await company.open('/company/applications')
  await company.click('Nila Test')
  await company.sees('Declared by the student, not verified')
  await company.sees('91.50%')
  await company.screenshot('eligibility-applicant')
})

test('an older branch text is kept until the student chooses a standard branch', async () => {
  sql("UPDATE students SET branch = 'E and C', branch_code = NULL WHERE roll_number = 'RULES01'")
  await tpo.page.reload()
  await tpo.sees('This branch is not in the standard list')

  await nila.open('/student/profile')
  await nila.click('Edit profile')
  await nila.fill({ phoneNumber: '9000000002' })
  await nila.click('Save changes')
  await nila.sees('Profile updated')
  await nila.sees('E and C')

  await nila.click('Edit profile')
  await nila.fill({ branch: 'ECE' })
  await nila.click('Save and send for review')
  await nila.sees('Electronics and Communication Engineering (ECE)')
})

test('changed pages fit a phone screen', async () => {
  assert.equal(await nila.overflowsOnMobile('/student/profile'), false)
  assert.equal(await nila.overflowsOnMobile(`/student/jobs/${openJob}`), false)
  assert.equal(await company.overflowsOnMobile('/company/jobs/new'), false)
  assert.equal(await company.overflowsOnMobile(`/company/jobs/${strictJob}`), false)
})

test('no unexpected browser errors', () => assert.deepEqual(app.problems, []))
