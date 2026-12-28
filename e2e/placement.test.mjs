// The whole placement workflow with four signed-in users:
// TPO creates companies, a company posts a job, students apply, the company selects.
import assert from 'node:assert/strict'
import { after, before, test } from 'node:test'
import { launch } from './browser.mjs'

let app, tpo, acme, globex, asha, ravi
let jobId, otherJobId

before(async () => {
  app = await launch()
  ;[tpo, acme, globex, asha, ravi] = await Promise.all(Array.from({ length: 5 }, () => app.newUser()))
})
after(() => app.close())

const createCompany = async (companyName, email) => {
  await tpo.open('/tpo/companies/new')
  await tpo.fill({ representativeName: `${companyName} Rep`, email, password: 'password123', companyName })
  await tpo.submit()
  await tpo.sees('Company account created')
}

const createStudent = async (user, name, email, profile) => {
  await user.register(name, email)
  await user.login(email)
  await user.isAt('/student/dashboard')
  if (!profile) return
  await user.open('/student/profile')
  await user.fill(profile)
  await user.submit()
  await user.sees('Profile created')
}

const openForReview = async (name) => {
  await tpo.open('/tpo/students')
  await tpo.click(name)
  await tpo.sees('Submitted details')
}

const verify = async (name) => {
  await openForReview(name)
  await tpo.click('Verify')
  await tpo.click('Verify profile')
  await tpo.sees('Profile verified')
}

const returnProfile = async (name, reason) => {
  await openForReview(name)
  await tpo.click('Return for correction')
  await tpo.fill({ reason })
  await tpo.submit()
  await tpo.sees('Profile returned to the student')
}

const publishJob = async (company, title) => {
  await company.open('/company/jobs/new')
  await company.fill({
    title,
    description: 'Build APIs with Spring Boot',
    location: 'Hyderabad',
    salary: '850000',
    vacancies: '5',
    minimumCgpa: '8',
    applicationDeadline: '2099-01-31',
  })
  await company.toggle('graduationYears', '2027')
  await company.submit()
  await company.sees('Draft saved')
  await company.click('Publish')
  await company.click('Publish job')
  await company.sees('Job published')
  return new URL(company.page.url()).pathname.split('/').pop()
}

test('TPO creates companies and duplicates are refused', async () => {
  await tpo.login('tpo@example.com')
  await tpo.isAt('/tpo/dashboard')
  await createCompany('Acme Labs', 'acme@example.com')
  await createCompany('Globex', 'globex@example.com')

  await tpo.open('/tpo/companies/new')
  await tpo.fill({ representativeName: 'Copy', email: 'acme@example.com', password: 'password123', companyName: 'Copy' })
  await tpo.submit()
  await tpo.sees('Email already registered')
})

test('company updates its profile', async () => {
  await acme.login('acme@example.com')
  await acme.isAt('/company/dashboard')
  await acme.open('/company/profile')
  await acme.click('Edit profile')
  await acme.fill({ industry: 'Cloud software' })
  await acme.submit()
  await acme.sees('Company profile updated')
})

test('an incomplete draft cannot be published, a complete one can', async () => {
  await acme.open('/company/jobs/new')
  await acme.fill({ title: 'Half finished' })
  await acme.submit()
  await acme.sees('Draft saved')
  await acme.click('Publish')
  await acme.click('Publish job')
  await acme.sees('not ready to publish')

  jobId = await publishJob(acme, 'Backend Engineer')
  await acme.sees('₹8,50,000 per year')
})

test('eligibility is explained and blocks applying', async () => {
  await createStudent(asha, 'Asha Rao', 'asha@example.com')
  await asha.open('/student/jobs')
  await asha.sees('Backend Engineer')
  await asha.sees('Profile needed')
  await asha.doesNotSee('Half finished')

  await asha.open('/student/profile')
  await asha.fill({ rollNumber: 'ASHA01', branch: 'CSE', graduationYear: '2026', cgpa: '7.5' })
  await asha.submit()
  await asha.sees('Profile created')
  await asha.open(`/student/jobs/${jobId}`)
  await asha.sees('Minimum CGPA required is 8.00; yours is 7.50')
  await asha.sees('Open to 2027 graduates only')
  assert.equal(await asha.hasButton('Apply'), false)
})

test('TPO returns a profile and the student corrects it', async () => {
  await openForReview('Asha Rao')
  await tpo.click('Return for correction')
  await tpo.submit()
  await tpo.sees('Tell the student what to correct')
  await returnProfile('Asha Rao', 'CGPA does not match the marksheet')
  await tpo.screenshot('student-returned')

  await asha.open('/student/dashboard')
  await asha.sees('CGPA does not match the marksheet')
  await asha.open('/student/profile')
  await asha.click('Edit profile')
  await asha.fill({ graduationYear: '2027', cgpa: '8.5' })
  await asha.click('Save and resubmit')
  await asha.sees('Profile sent for review')

  await asha.open(`/student/jobs/${jobId}`)
  await asha.sees('Verification needed')
  assert.equal(await asha.hasButton('Apply'), false)
})

test('TPO cannot verify details that changed after the page was opened', async () => {
  await openForReview('Asha Rao')
  await asha.open('/student/profile')
  await asha.click('Edit profile')
  await asha.fill({ cgpa: '8.6' })
  await asha.submit()
  await asha.sees('Profile updated')

  await tpo.click('Verify')
  await tpo.click('Verify profile')
  await tpo.sees('The student changed this profile after you opened it')
  await tpo.sees('8.60')
  await verify('Asha Rao')
})

test('the server refuses a student whose profile was returned while the page was open', async () => {
  await asha.open(`/student/jobs/${jobId}`)
  await asha.sees('You meet the requirements')
  await returnProfile('Asha Rao', 'Please confirm the branch')
  await asha.click('Apply')
  await asha.click('Submit application')
  await asha.sees('You are not eligible for this job')

  await asha.open('/student/profile')
  await asha.click('Edit profile')
  await asha.click('Save and resubmit')
  await asha.sees('Profile sent for review')
  await verify('Asha Rao')
})

test('eligible student applies once', async () => {
  await asha.open(`/student/jobs/${jobId}`)
  await asha.choose('resume', 'Use a link instead')
  await asha.fill({ resumeUrl: 'my-cv.pdf' })
  await asha.submit()
  await asha.sees('Enter a full link')

  await asha.fill({ resumeUrl: 'https://example.com/asha.pdf' })
  await asha.submit()
  await asha.sees('Apply for this job?')
  await asha.screenshot('apply-dialog')
  // Two clicks in the same moment must still create one application.
  await asha.page.evaluate(() => {
    const button = [...document.querySelectorAll('dialog[open] button')].pop()
    button.click()
    button.click()
  })
  await asha.sees('Application submitted')
  await asha.sees('You have already applied for this job')
  assert.equal(await asha.hasButton('Apply'), false)
  await asha.screenshot('job-applied')

  await asha.open('/student/jobs')
  await asha.sees('Applied')
  await asha.open('/student/applications')
  await asha.sees('1 of 1 shown')
  await asha.screenshot('my-applications')
})

test('student withdraws and cannot apply again', async () => {
  await createStudent(ravi, 'Ravi Kumar', 'ravi@example.com', {
    rollNumber: 'RAVI01',
    branch: 'CSE',
    graduationYear: '2027',
    cgpa: '9',
  })
  await verify('Ravi Kumar')
  await ravi.open(`/student/jobs/${jobId}`)
  await ravi.click('Apply')
  await ravi.click('Submit application')
  await ravi.sees('Application submitted')

  await ravi.open('/student/applications')
  await ravi.click('Withdraw application for Backend Engineer')
  await ravi.sees('Withdraw this application?')
  await ravi.click('Withdraw application')
  await ravi.sees('Application withdrawn')
  await ravi.open(`/student/jobs/${jobId}`)
  await ravi.sees('Withdrawn')
  assert.equal(await ravi.hasButton('Apply'), false)
})

test('company filters applicants, and another company sees none', async () => {
  await acme.open(`/company/jobs/${jobId}`)
  await acme.click('View applicants')
  await acme.isAt(`/company/jobs/${jobId}/applicants`)
  await acme.sees('2 of 2 shown')
  await acme.screenshot('applicants')
  await acme.search('asha01')
  await acme.sees('1 of 2 shown')
  await acme.search('')
  await acme.filter('Filter by branch', 'CSE')
  await acme.sees('2 of 2 shown')
  await acme.filter('Filter by status', 'WITHDRAWN')
  await acme.sees('1 of 2 shown')
  await acme.sees('Ravi Kumar')

  await globex.login('globex@example.com')
  await globex.isAt('/company/dashboard')
  await globex.open(`/company/jobs/${jobId}/applicants`)
  await globex.sees('Job not found')
  await globex.open('/company/applications')
  await globex.sees('No applicants yet')
})

test('company shortlists, closes the job, then selects', async () => {
  await acme.open(`/company/jobs/${jobId}/applicants`)
  await acme.sees('Asha Rao')
  assert.equal(await acme.hasButton('Select'), false)
  await acme.click('Shortlist Asha Rao')
  await acme.click('Shortlist applicant')
  await acme.sees('Applicant shortlisted')

  await asha.open('/student/applications')
  await asha.sees('Shortlisted')

  await acme.open(`/company/jobs/${jobId}`)
  await acme.click('Close job')
  await acme.sees('Close this job?')
  await acme.click('Close job')
  await acme.sees('Job closed')

  await acme.open('/company/applications')
  await acme.click('Asha Rao')
  // The list has a button with the same name, so wait until the details page has replaced it.
  await acme.sees('Back to all applicants')
  await acme.click('Select Asha Rao')
  await acme.sees('This cannot be undone')
  await acme.click('Select applicant')
  await acme.sees('Applicant selected')
  await acme.screenshot('applicant-details')
  assert.equal(await acme.hasButton('Reject'), false)
})

test('student still sees the application after the job closes', async () => {
  await asha.open(`/student/jobs/${jobId}`)
  await asha.sees('This job is not available')
  await asha.open('/student/applications')
  await asha.click('View application for Backend Engineer')
  await asha.sees('Progress')
  await asha.sees('Selected')
  assert.equal(await asha.hasButton('Withdraw'), false)
})

test('a selected student cannot apply for another job', async () => {
  const id = await publishJob(globex, 'Data Analyst')
  await asha.open('/student/jobs')
  await asha.sees('Already placed')
  await asha.open(`/student/jobs/${id}`)
  await asha.sees('You are already placed through campus placement')
  assert.equal(await asha.hasButton('Apply'), false)
  await asha.screenshot('already-placed')
  otherJobId = id
})

test('a page left open cannot overwrite a newer status', async () => {
  const id = otherJobId
  await ravi.open(`/student/jobs/${id}`)
  await ravi.click('Apply')
  await ravi.click('Submit application')
  await ravi.sees('Application submitted')

  await globex.open(`/company/jobs/${id}/applicants`)
  await globex.sees('Ravi Kumar')
  await ravi.open('/student/applications')
  await ravi.click('Withdraw application for Data Analyst')
  await ravi.click('Withdraw application')
  await ravi.sees('Application withdrawn')

  await globex.click('Shortlist Ravi Kumar')
  await globex.click('Shortlist applicant')
  await globex.sees('This application is withdrawn and cannot be changed to shortlisted')
  await globex.sees('Final')
})

test('TPO tracks placements but gets no actions', async () => {
  await tpo.open('/tpo/applications')
  await tpo.sees('3 of 3 shown')
  await tpo.screenshot('tpo-tracking')
  await tpo.filter('Filter by company', 'Globex')
  await tpo.sees('1 of 3 shown')
  await tpo.filter('Filter by company', '')
  await tpo.filter('Filter by status', 'SELECTED')
  await tpo.sees('1 of 3 shown')
  await tpo.click('Asha Rao')
  await tpo.sees('Progress')
  for (const action of ['Shortlist', 'Select', 'Reject']) assert.equal(await tpo.hasButton(action), false)
})

test('dashboards show the real counts', async () => {
  const stat = (user, label) =>
    user.page.evaluate(
      (l) => [...document.querySelectorAll('dt')].filter((dt) => dt.innerText === l).map((dt) => dt.nextElementSibling.innerText),
      label,
    )

  await tpo.open('/tpo/dashboard')
  await tpo.sees('Students placed')
  assert.deepEqual(await stat(tpo, 'Students placed'), ['1'])
  assert.deepEqual(await stat(tpo, 'Selections'), ['1'])
  assert.deepEqual(await stat(tpo, 'Registered'), ['2'])
  await tpo.screenshot('tpo-dashboard')

  await acme.open('/company/dashboard')
  await acme.sees('Shortlisted')
  assert.deepEqual(await stat(acme, 'Selected'), ['1'])
  assert.deepEqual(await stat(acme, 'Closed'), ['1'])
  assert.deepEqual(await stat(acme, 'Draft'), ['1'])
  await acme.screenshot('company-dashboard')

  await asha.open('/student/dashboard')
  await asha.sees('Your applications')
  await asha.sees('Shortlisted')
  assert.deepEqual(await stat(asha, 'Selected'), ['1'])
  await asha.screenshot('student-dashboard')
})

test('main pages fit a phone screen', async () => {
  const pages = [
    [asha, ['/student/dashboard', '/student/applications', '/student/jobs']],
    [acme, ['/company/dashboard', '/company/jobs', `/company/jobs/${jobId}`, '/company/applications']],
    [tpo, ['/tpo/dashboard', '/tpo/students', '/tpo/applications', '/tpo/companies', '/tpo/jobs']],
  ]
  for (const [user, paths] of pages) {
    for (const path of paths) assert.equal(await user.overflowsOnMobile(path), false, path)
  }
})

test('no unexpected browser errors', () => assert.deepEqual(app.problems, []))
