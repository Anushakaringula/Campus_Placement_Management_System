// Placement drives: the TPO schedules them, a company adds jobs, students apply, a drive ends.
import assert from 'node:assert/strict'
import { after, before, test } from 'node:test'
import { launch } from './browser.mjs'

let app, tpo, initech, umbrella, meera
let driveId, jobId

const FULL_DAY = '9:00 am to 5:00 pm IST'
const DRIVE_OPTION = `20 Feb 2099, ${FULL_DAY}, Offline`

before(async () => {
  app = await launch()
  ;[tpo, initech, umbrella, meera] = await Promise.all(Array.from({ length: 4 }, () => app.newUser()))
})
after(() => app.close())

const idFrom = (user) => new URL(user.page.url()).pathname.split('/').pop()

/** `day` is the drive date as the slot list shows it, such as "20 Feb 2099". */
const createDrive = async (company, date, day, deadline) => {
  await tpo.createSlot(date)
  await tpo.open('/tpo/drives/new')
  await tpo.choose('companyId', company)
  await tpo.choose('slotId', `${day}, ${FULL_DAY}`)
  await tpo.choose('mode', 'Offline')
  await tpo.fill({ registrationDeadline: deadline, venue: 'Seminar hall' })
  await tpo.submit()
  await tpo.sees('Placement drive created')
  return idFrom(tpo)
}

const createDraft = async (title, drive) => {
  await initech.open('/company/jobs/new')
  await initech.fill({
    title,
    description: 'Build APIs',
    location: 'Hyderabad',
    salary: '700000',
    vacancies: '5',
    applicationDeadline: '2099-02-28',
  })
  if (drive) await initech.choose('driveId', drive)
  await initech.submit()
  await initech.sees('Draft saved')
  return idFrom(initech)
}

const publish = async () => {
  await initech.click('Publish')
  await initech.click('Publish job')
}

const apply = async (id) => {
  await meera.open(`/student/jobs/${id}`)
  await meera.click('Apply')
  await meera.click('Submit application')
}

test('two companies and a verified student are ready', async () => {
  await tpo.login('tpo@example.com')
  await tpo.isAt('/tpo/dashboard')
  for (const [companyName, email] of [['Initech', 'initech@example.com'], ['Umbrella', 'umbrella@example.com']]) {
    await tpo.open('/tpo/companies/new')
    await tpo.fill({ representativeName: 'Rep', email, password: 'password123', companyName })
    await tpo.submit()
    await tpo.sees('Company account created')
  }

  await meera.register('Meera Iyer', 'meera@example.com')
  await meera.login('meera@example.com')
  await meera.isAt('/student/dashboard')
  await meera.open('/student/profile')
  await meera.fill({ rollNumber: 'MEERA01', branch: 'CSE', graduationYear: '2027', cgpa: '9' })
  await meera.submit()
  await meera.sees('Profile created')
  await tpo.open('/tpo/students')
  await tpo.click('Meera Iyer')
  await tpo.click('Verify')
  await tpo.click('Verify profile')
  await tpo.sees('Profile verified')
})

test('drive form checks the slot, deadline, mode and venue', async () => {
  await tpo.createSlot('2099-01-20')
  await tpo.open('/tpo/drives')
  await tpo.sees('No placement drives yet')
  await tpo.click('Create drive')
  await tpo.sees('Create placement drive')
  await tpo.submit()
  await tpo.sees('Choose a company')
  await tpo.sees('Registration deadline is required')

  await tpo.choose('companyId', 'Initech')
  await tpo.choose('mode', 'Hybrid')
  await tpo.choose('slotId', `20 Jan 2099, ${FULL_DAY}`)
  await tpo.fill({ registrationDeadline: '2099-01-21' })
  await tpo.submit()
  await tpo.sees('Add a venue for an offline or hybrid drive')
  await tpo.fill({ venue: 'Main hall' })
  await tpo.submit()
  await tpo.sees('The registration deadline cannot be after the drive date')
  await tpo.screenshot('drive-form')

  await tpo.fill({ registrationDeadline: '2020-02-10' })
  await tpo.submit()
  await tpo.sees('The registration deadline must be today or later')

  await tpo.choose('mode', 'Online')
  assert.equal(await tpo.page.$('form [name=venue]'), null)
})

test('TPO creates and edits a drive, but not its company', async () => {
  driveId = await createDrive('Initech', '2099-02-20', '20 Feb 2099', '2099-02-10')
  await tpo.click('Edit')
  await tpo.sees('Cannot be changed after creation')
  assert.equal(await tpo.page.$('form [name=companyId]'), null)
  await tpo.fill({ venue: 'Auditorium' })
  await tpo.submit()
  await tpo.sees('Placement drive updated')
  await tpo.sees('Auditorium')
  await createDrive('Umbrella', '2099-03-20', '20 Mar 2099', '2099-03-10')

  await tpo.open('/tpo/drives')
  await tpo.sees('2 of 2 shown')
  await tpo.search('auditorium')
  await tpo.sees('1 of 2 shown')
  await tpo.search('')
  await tpo.filter('Filter by status', 'CANCELLED')
  await tpo.sees('No matching drives')
  await tpo.filter('Filter by status', '')
  await tpo.screenshot('tpo-drives')
})

test('a company sees and uses only its own drives', async () => {
  await umbrella.login('umbrella@example.com')
  await umbrella.isAt('/company/dashboard')
  await umbrella.open(`/company/drives/${driveId}`)
  await umbrella.sees('Placement drive not found')

  await initech.login('initech@example.com')
  await initech.isAt('/company/dashboard')
  await initech.open('/company/drives')
  await initech.sees('1 of 1 shown')
  await initech.open('/company/jobs/new')
  await initech.sees(DRIVE_OPTION)
  await initech.doesNotSee('20 Mar 2099')

  jobId = await createDraft('Platform Engineer', DRIVE_OPTION)
  await initech.sees('View drive')
  await publish()
  await initech.sees('Job published')
})

test('editing a draft keeps, removes and restores its drive', async () => {
  const id = await createDraft('Second role', DRIVE_OPTION)
  await initech.open(`/company/jobs/${id}/edit`)
  await initech.sees(DRIVE_OPTION)
  await initech.fill({ title: 'Support Engineer' })
  await initech.submit()
  await initech.sees('Draft updated')
  await initech.sees('View drive')

  for (const [option, shown] of [['No drive (standalone job)', false], [DRIVE_OPTION, true]]) {
    await initech.open(`/company/jobs/${id}/edit`)
    await initech.choose('driveId', option)
    await initech.submit()
    await initech.sees('Draft updated')
    await initech[shown ? 'sees' : 'doesNotSee']('View drive')
  }
  await initech.open(`/company/drives/${driveId}`)
  await initech.sees('Support Engineer')
  await initech.sees('Platform Engineer')
  await initech.screenshot('company-drive')
})

test('student finds the drive and applies through it', async () => {
  await meera.open('/student/drives')
  await meera.sees('2 of 2 shown')
  await meera.click('Initech')
  await meera.sees('Auditorium')
  await meera.sees('20 Feb 2099, 9:00 am to 5:00 pm IST')
  await meera.sees('Platform Engineer')
  await meera.doesNotSee('Support Engineer')
  // The drive closes on 10 Feb, before the job's own deadline of 28 Feb.
  await meera.sees('10 Feb 2099')
  await meera.doesNotSee('28 Feb 2099')
  await meera.screenshot('student-drive')

  await tpo.open(`/tpo/drives/${driveId}`)
  await tpo.click('Start drive')
  await tpo.sees('Start this drive?')
  await tpo.click('Start now')
  await tpo.sees('Drive started')
  assert.equal(await tpo.hasButton('Edit'), false)

  await apply(jobId)
  await meera.sees('Application submitted')
})

test('a drive cancelled while the page is open blocks the application', async () => {
  const id = await createDrive('Initech', '2099-05-20', '20 May 2099', '2099-05-10')
  const job = await createDraft('Late role', `20 May 2099, ${FULL_DAY}, Offline`)
  await publish()
  await initech.sees('Job published')
  await meera.open(`/student/jobs/${job}`)
  await meera.sees('You meet the requirements')

  await tpo.open(`/tpo/drives/${id}`)
  await tpo.click('Cancel drive')
  await tpo.sees('Existing applications are kept')
  await tpo.screenshot('cancel-dialog')
  await tpo.click('Yes, cancel drive')
  await tpo.sees('Drive cancelled')
  assert.equal(await tpo.hasButton('Cancel drive'), false)

  await meera.click('Apply')
  await meera.click('Submit application')
  await meera.sees('The placement drive for this job was cancelled')
  await meera.sees('Not eligible')
  await meera.doesNotSee('View drive')
  assert.equal(await meera.hasButton('Apply'), false)
  await meera.screenshot('drive-cancelled-job')
  await meera.open('/student/jobs')
  await meera.sees('Platform Engineer')
  await meera.doesNotSee('Late role')
  await meera.open(`/student/drives/${id}`)
  await meera.sees('This drive is not available')
})

test('a draft in an ended drive cannot be published until it leaves the drive', async () => {
  const id = await createDrive('Initech', '2099-06-20', '20 Jun 2099', '2099-06-10')
  const job = await createDraft('Stranded role', `20 Jun 2099, ${FULL_DAY}, Offline`)
  await tpo.open(`/tpo/drives/${id}`)
  await tpo.click('Cancel drive')
  await tpo.click('Yes, cancel drive')
  await tpo.sees('Drive cancelled')

  await publish()
  await initech.sees('The placement drive for this job was cancelled')
  await initech.open(`/company/jobs/${job}/edit`)
  await initech.sees(`20 Jun 2099, ${FULL_DAY}, Offline (Cancelled)`)
  await initech.submit()
  await initech.sees('This placement drive has ended')
  await initech.choose('driveId', 'No drive (standalone job)')
  await initech.submit()
  await initech.sees('Draft updated')
  await publish()
  await initech.sees('Job published')
  await meera.open('/student/jobs')
  await meera.sees('Stranded role')
})

test('after completion the company still processes the applicant', async () => {
  await tpo.open(`/tpo/drives/${driveId}`)
  await tpo.click('Complete drive')
  await tpo.click('Complete now')
  await tpo.sees('Drive completed')
  for (const action of ['Start drive', 'Complete drive', 'Cancel drive']) assert.equal(await tpo.hasButton(action), false)

  await initech.open(`/company/jobs/${jobId}/applicants`)
  await initech.click('Shortlist Meera Iyer')
  await initech.click('Shortlist applicant')
  await initech.sees('Applicant shortlisted')
  await meera.open('/student/applications')
  await meera.sees('Platform Engineer')
  await meera.sees('Shortlisted')
})

test('dashboards show drive counts', async () => {
  const drives = (user) =>
    user.page.evaluate(() => {
      const card = [...document.querySelectorAll('section')].find((el) => el.querySelector('h2')?.innerText === 'Placement drives')
      return [...card.querySelectorAll('dt')].map((dt) => `${dt.innerText} ${dt.nextElementSibling.innerText}`)
    })

  await tpo.open('/tpo/dashboard')
  await tpo.sees('Cancelled')
  assert.deepEqual(await drives(tpo), ['Total 4', 'Scheduled 1', 'Ongoing 0', 'Completed 1', 'Cancelled 2'])
  await initech.open('/company/dashboard')
  await initech.sees('Placement drives')
  await initech.sees('Cancelled')
  assert.deepEqual(await drives(initech), ['Total 3', 'Scheduled 0', 'Ongoing 0', 'Completed 1', 'Cancelled 2'])
  await meera.open('/student/dashboard')
  await meera.sees('Ongoing')
  assert.deepEqual(await drives(meera), ['Scheduled 1', 'Ongoing 0'])
})

test('drive pages fit a phone screen', async () => {
  const pages = [
    [tpo, ['/tpo/drives', '/tpo/drives/new', `/tpo/drives/${driveId}`]],
    [initech, ['/company/drives', `/company/drives/${driveId}`, '/company/jobs/new']],
    [meera, ['/student/drives']],
  ]
  for (const [user, paths] of pages) {
    for (const path of paths) assert.equal(await user.overflowsOnMobile(path), false, path)
  }
})

test('no unexpected browser errors', () => assert.deepEqual(app.problems, []))
