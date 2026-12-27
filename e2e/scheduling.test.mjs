// Drive slots: the TPO opens times, companies request them, the TPO decides, students see the result.
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { after, before, test } from 'node:test'
import { launch } from './browser.mjs'

let app, tpo, wayne, stark, student

before(async () => {
  app = await launch()
  ;[tpo, wayne, stark, student] = await Promise.all(Array.from({ length: 4 }, () => app.newUser()))
})
after(() => app.close())

const sql = (statement) =>
  execFileSync('psql', [
    '-qAt', '-v', 'ON_ERROR_STOP=1', '-h', '127.0.0.1', '-p', process.env.E2E_DB_PORT,
    '-U', 'placement_user', '-d', 'campus_placement', '-c', statement,
  ]).toString().trim()

const idFrom = (user) => new URL(user.page.url()).pathname.split('/').pop()
/** A slot in the calendar, by the date and time at the start of its text. */
const slotLink = async (user, start) =>
  (await user.page.$$eval('main td a', (all) => all.map((a) => a.textContent))).find((text) => text.startsWith(start)) ?? null
const openSlot = async (user, text) => {
  const find = (t) => [...document.querySelectorAll('main td a')].find((a) => a.textContent === t)
  await (await user.page.waitForFunction(find, {}, text)).click()
}
const slotId = (startAt) => sql(`SELECT id FROM drive_slots WHERE start_at = '${startAt}'`)

const fillBooking = async (user, title, mode = 'Offline') => {
  await user.fill({
    driveTitle: title,
    expectedParticipants: '150',
    registrationDeadline: '2098-01-02',
    recruitmentRounds: 'Online test\nTechnical interview',
  })
  await user.choose('mode', mode)
}

const requestSlot = async (user, startAt, title, mode) => {
  await user.open(`/company/slots/${slotId(startAt)}/book`)
  await fillBooking(user, title, mode)
  await user.submit()
  await user.sees('Booking request sent')
  await user.sees('Waiting for the placement office')
  return idFrom(user)
}

test('two companies and a student are ready', async () => {
  await tpo.login('tpo@example.com')
  await tpo.isAt('/tpo/dashboard')
  for (const [companyName, email] of [['Wayne Systems', 'wayne@example.com'], ['Stark Labs', 'stark@example.com']]) {
    await tpo.open('/tpo/companies/new')
    await tpo.fill({ representativeName: 'Rep', email, password: 'password123', companyName })
    await tpo.submit()
    await tpo.sees('Company account created')
  }
  await wayne.login('wayne@example.com')
  await wayne.isAt('/company/dashboard')
  await stark.login('stark@example.com')
  await stark.isAt('/company/dashboard')
  await student.register('Nisha Rao', 'nisha@example.com')
  await student.login('nisha@example.com')
  await student.isAt('/student/dashboard')
})

test('the slot form refuses missing, reversed, past and overlapping times', async () => {
  await tpo.open('/tpo/slots/new')
  await tpo.submit()
  await tpo.sees('Date is required')
  await tpo.sees('Start time is required')
  await tpo.fill({ date: '2098-01-05', startAt: '13:00', endAt: '09:00' })
  await tpo.submit()
  await tpo.sees('The end time must be after the start time')
  await tpo.fill({ date: '2020-01-05' })
  await tpo.click('Morning')
  await tpo.submit()
  await tpo.sees('The slot must start in the future')

  await tpo.fill({ date: '2098-01-06' })
  await tpo.submit()
  await tpo.sees('Slot created')
  await tpo.sees('6 Jan 2098, 9:00 am to 1:00 pm IST')

  await tpo.open('/tpo/slots/new')
  await tpo.fill({ date: '2098-01-06', startAt: '12:00', endAt: '15:00' })
  await tpo.submit()
  await tpo.sees('This time overlaps the slot on 6 Jan 2098 from 9:00 am to 1:00 pm')
  await tpo.screenshot('slot-form-overlap')

  // Starting exactly when the other slot ends is fine.
  await tpo.click('Afternoon')
  await tpo.submit()
  await tpo.sees('Slot created')
  for (const date of ['2098-01-08', '2098-01-15', '2098-02-10']) await tpo.createSlot(date)
})

test('the TPO edits, blocks and unblocks a slot', async () => {
  await tpo.open(`/tpo/slots/${slotId('2098-01-08 09:00')}`)
  await tpo.click('Edit')
  await tpo.sees('Edit slot')
  await tpo.fill({ endAt: '16:00' })
  await tpo.submit()
  await tpo.sees('Slot updated')
  await tpo.sees('9:00 am to 4:00 pm IST')

  await tpo.click('Block slot')
  await tpo.click('Block now')
  await tpo.sees('Say why the slot is blocked')
  await tpo.fill({ reason: 'Mid-semester exams' })
  await tpo.click('Block now')
  await tpo.sees('Slot blocked')
  await tpo.sees('Mid-semester exams')
  await wayne.open(`/company/slots/${slotId('2098-01-08 09:00')}/book`)
  await wayne.sees('This slot is no longer available')

  await tpo.click('Unblock slot')
  await tpo.click('Unblock now')
  await tpo.sees('Slot unblocked')
  await tpo.doesNotSee('Mid-semester exams')
  await tpo.click('Block slot')
  await tpo.fill({ reason: 'Holiday' })
  await tpo.click('Block now')
  await tpo.sees('Reason for blocking')
})

test('a company finds a slot in the calendar and the list, and its request is checked', async () => {
  await wayne.open('/company/slots')
  await wayne.sees('January 2098')
  await wayne.screenshot('company-calendar')
  assert.equal(await slotLink(wayne, '8 Jan 2098'), null, 'blocked slots are hidden')
  await wayne.click('Next month')
  await wayne.sees('February 2098')
  await wayne.click('List')
  await wayne.sees('15 Jan 2098')
  await wayne.filterDate('From date', '2098-02-01')
  await wayne.filterDate('To date', '2098-02-28')
  await wayne.sees('10 Feb 2098')
  await wayne.doesNotSee('15 Jan 2098')
  await wayne.filterDate('From date', '2098-01-01')
  // Not the link with the same name in the sidebar.
  await wayne.page.locator('main button ::-p-text(Calendar)').click()
  await wayne.sees('January 2098')
  await openSlot(wayne, '6 Jan 2098, 9:00 am to 1:00 pm, Available')

  await wayne.sees('Request a placement drive')
  await wayne.submit()
  await wayne.sees('Drive title is required')
  await wayne.sees('Choose a mode')
  await wayne.sees('Enter a whole number from 1 to 100000')
  await fillBooking(wayne, 'Wayne campus hiring')
  await wayne.fill({ registrationDeadline: '2098-01-07' })
  await wayne.submit()
  await wayne.sees('The registration deadline cannot be after the drive date')
  await wayne.fill({ registrationDeadline: '2098-01-02' })
  await wayne.screenshot('booking-form')
  await wayne.submit()
  await wayne.sees('Booking request sent')
  await wayne.sees('6 Jan 2098, 9:00 am to 1:00 pm IST')
})

test('a rejected request shows its reason and releases the slot', async () => {
  await stark.open('/company/slots')
  await stark.sees('January 2098')
  assert.equal(await slotLink(stark, '6 Jan 2098, 9:00 am'), null, 'reserved slots are hidden')
  await student.open('/student/drives')
  await student.doesNotSee('Loading')
  await student.doesNotSee('Wayne Systems')

  await tpo.open('/tpo/booking-requests?status=PENDING')
  await tpo.sees('1 of 1 shown')
  await tpo.click('Wayne campus hiring')
  await tpo.sees('Technical interview')
  await tpo.screenshot('request-review')
  await tpo.click('Reject')
  await tpo.click('Reject request')
  await tpo.sees('Tell the company why')
  await tpo.fill({ reason: 'The hall is being repaired' })
  await tpo.click('Reject request')
  await tpo.sees('Request rejected')
  assert.equal(await tpo.hasButton('Approve'), false)

  await wayne.open('/company/booking-requests')
  await wayne.sees('Rejected')
  await wayne.click('Wayne campus hiring')
  await wayne.sees('The hall is being repaired')
  await stark.open('/company/slots')
  await openSlot(stark, '6 Jan 2098, 9:00 am to 1:00 pm, Available')
  await stark.sees('Request a placement drive')
})

test('a company cancels its own request, but cannot open another one', async () => {
  const id = await requestSlot(wayne, '2098-01-06 13:00', 'Changed our mind')
  await stark.open(`/company/booking-requests/${id}`)
  await stark.sees('Booking request not found')

  await wayne.click('Cancel request')
  await wayne.click('Yes, cancel request')
  await wayne.sees('Request cancelled')
  assert.equal(await wayne.hasButton('Cancel request'), false)
  assert.equal(sql(`SELECT status FROM drive_slots WHERE start_at = '2098-01-06 13:00'`), 'AVAILABLE')
})

test('when two companies want one slot, the slower one gets the remaining slots', async () => {
  const path = `/company/slots/${slotId('2098-01-06 09:00')}/book`
  for (const user of [wayne, stark]) {
    await user.open(path)
    await user.sees('Request a placement drive')
  }
  await fillBooking(wayne, 'Wayne campus hiring again')
  await fillBooking(stark, 'Stark hiring')
  await wayne.submit()
  await wayne.sees('Booking request sent')

  await stark.submit()
  await stark.sees('This slot is no longer available. Choose another slot')
  await stark.isAt('/company/slots')
  await stark.sees('January 2098')
  assert.equal(await slotLink(stark, '6 Jan 2098, 9:00 am'), null)
  assert.notEqual(await slotLink(stark, '6 Jan 2098, 1:00 pm'), null)
  await stark.screenshot('slot-taken')
})

test('an approved request becomes a drive that the company and students see', async () => {
  await tpo.open('/tpo/slots')
  await tpo.sees('January 2098')
  await tpo.screenshot('tpo-calendar')
  await openSlot(tpo, '6 Jan 2098, 9:00 am to 1:00 pm, Wayne Systems, Reserved')
  await tpo.click('Review request')
  await tpo.click('Approve')
  await tpo.click('Approve request')
  await tpo.sees('Add a venue for an offline or hybrid drive')
  await tpo.fill({ venue: 'Main auditorium' })
  await tpo.screenshot('approve-dialog')
  await tpo.click('Approve request')
  await tpo.sees('Request approved and drive scheduled')
  await tpo.sees('Confirmed drive')

  await wayne.open('/company/booking-requests')
  await wayne.click('Wayne campus hiring again')
  await wayne.sees('Confirmed drive')
  await wayne.sees('Main auditorium')
  await wayne.screenshot('company-confirmed')
  await wayne.click('View drive')
  await wayne.sees('Jobs in this drive')

  await student.open('/student/drives')
  await student.sees('Wayne campus hiring again')
  await student.sees('9:00 am to 1:00 pm')
  await student.click('Wayne Systems')
  await student.sees('6 Jan 2098, 9:00 am to 1:00 pm IST')
  await student.sees('Main auditorium')
  await student.doesNotSee('Technical interview')
  await student.screenshot('student-confirmed')
})

test('approving a request that was just cancelled refreshes the page', async () => {
  const id = await requestSlot(stark, '2098-01-06 13:00', 'Stark hiring', 'Online')
  await tpo.open(`/tpo/booking-requests/${id}`)
  await tpo.sees('Stark hiring')
  await stark.click('Cancel request')
  await stark.click('Yes, cancel request')
  await stark.sees('Request cancelled')

  await tpo.click('Approve')
  await tpo.click('Approve request')
  await tpo.sees('This request is cancelled and cannot be changed to approved')
  await tpo.sees('Not reviewed')
  assert.equal(await tpo.hasButton('Approve'), false)
})

test('a drive form keeps its details when its slot is taken, and loads the slots again', async () => {
  const slot = '15 Jan 2098, 9:00 am to 5:00 pm IST'
  await tpo.open('/tpo/drives/new')
  await tpo.choose('companyId', 'Wayne Systems')
  await tpo.choose('slotId', slot)
  await tpo.choose('mode', 'Online')
  await tpo.fill({ title: 'Direct visit', registrationDeadline: '2098-01-02' })
  await requestSlot(stark, '2098-01-15 09:00', 'Stark first', 'Online')

  await tpo.submit()
  await tpo.sees('This slot is no longer available')
  await tpo.page.waitForFunction(() => document.querySelector('[name=slotId]').options.length > 1)
  const form = await tpo.page.evaluate(() => {
    const { title, slotId } = document.querySelector('main form').elements
    return { title: title.value, slot: slotId.value, options: [...slotId.options].map((option) => option.text) }
  })
  assert.equal(form.title, 'Direct visit')
  assert.equal(form.slot, '')
  assert.ok(!form.options.includes(slot))
  await tpo.submit()
  await tpo.sees('Choose a slot')
})

test('rescheduling and cancelling a drive update its slot and request', async () => {
  const driveId = sql(`SELECT id FROM placement_drives WHERE title = 'Wayne campus hiring again'`)
  await tpo.open(`/tpo/drives/${driveId}`)
  await tpo.click('Reschedule')
  await tpo.sees('Interviews keep their own times')
  await tpo.choose('slotId', '10 Feb 2098, 9:00 am to 5:00 pm IST')
  await tpo.screenshot('reschedule-form')
  await tpo.submit()
  await tpo.sees('Drive scheduled')
  await tpo.sees('10 Feb 2098, 9:00 am to 5:00 pm IST')
  assert.equal(sql(`SELECT status FROM drive_slots WHERE start_at = '2098-01-06 09:00'`), 'AVAILABLE')
  await student.open(`/student/drives/${driveId}`)
  await student.sees('10 Feb 2098, 9:00 am to 5:00 pm IST')

  await tpo.click('Cancel drive')
  await tpo.sees('Its slot becomes available again')
  await tpo.click('Yes, cancel drive')
  await tpo.sees('Drive cancelled')
  assert.equal(sql(`SELECT status FROM drive_slots WHERE start_at = '2098-02-10 09:00'`), 'AVAILABLE')
  await wayne.open('/company/booking-requests')
  await wayne.click('Wayne campus hiring again')
  await wayne.sees('Cancelled drive')
  await student.open(`/student/drives/${driveId}`)
  await student.sees('This drive is not available')
})

test('a drive from before the calendar gets a slot before anything else', async () => {
  // The check accepts only rows that existed before migration 003, so recreate that situation.
  sql(`
    ALTER TABLE placement_drives DROP CONSTRAINT chk_active_drive_has_slot;
    INSERT INTO placement_drives (company_id, drive_date, registration_deadline, mode, status)
      SELECT id, '2098-01-06', '2098-01-02', 'ONLINE', 'SCHEDULED' FROM companies WHERE company_name = 'Stark Labs';
    ALTER TABLE placement_drives ADD CONSTRAINT chk_active_drive_has_slot
      CHECK (slot_id IS NOT NULL OR status IN ('COMPLETED', 'CANCELLED')) NOT VALID;`)
  const id = sql('SELECT id FROM placement_drives WHERE slot_id IS NULL')

  await wayne.open('/company/slots')
  await wayne.sees('February 2098')
  await tpo.open(`/tpo/drives/${id}`)
  await tpo.sees('This drive has a date but no time')
  await tpo.sees('Not decided yet')
  assert.equal(await tpo.hasButton('Start drive'), false)
  await tpo.screenshot('legacy-drive')
  await tpo.click('Assign slot')
  await tpo.sees('Assign a slot')
  await tpo.choose('slotId', '6 Jan 2098, 9:00 am to 1:00 pm IST')
  await tpo.submit()
  await tpo.sees('Drive scheduled')
  await tpo.sees('6 Jan 2098, 9:00 am to 1:00 pm IST')
  // The page is still loading right after the redirect, so this waits.
  await tpo.sees('Start drive')
})

test('the TPO filters the calendar by status, company and dates', async () => {
  await tpo.open('/tpo/slots')
  await tpo.click('List')
  await tpo.filter('Filter by status', 'BLOCKED')
  await tpo.sees('Holiday')
  await tpo.filter('Filter by status', 'RESERVED')
  await tpo.sees('Stark Labs')
  await tpo.sees('15 Jan 2098')
  await tpo.filter('Filter by status', '')
  await tpo.search('wayne')
  await tpo.sees('No matching slots')
  await tpo.search('')
  await tpo.filterDate('From date', '2098-01-01')
  await tpo.filterDate('To date', '2098-01-06')
  await tpo.sees('2 of')
  await tpo.doesNotSee('15 Jan 2098')
  await tpo.screenshot('tpo-slot-list')
})

test('dashboards show slots and pending requests', async () => {
  const card = (user, title) =>
    user.page.evaluate((t) => {
      const section = [...document.querySelectorAll('section')].find((el) => el.querySelector('h2')?.innerText === t)
      return [...section.querySelectorAll('dt')].map((dt) => `${dt.innerText} ${dt.nextElementSibling.innerText}`)
    }, title)

  await tpo.open('/tpo/dashboard')
  await tpo.sees('Pending requests')
  const slots = await card(tpo, 'Drive slots')
  assert.ok(slots.includes('Pending requests 1'), slots.join())
  assert.ok(slots.includes('Blocked 1'), slots.join())
  await tpo.click('Review requests')
  await tpo.sees('Stark first')
  await tpo.doesNotSee('Wayne campus hiring')

  await stark.open('/company/dashboard')
  await stark.sees('Waiting for review')
  assert.deepEqual(await card(stark, 'Booking requests'), ['Waiting for review 1'])
})

test('scheduling pages fit a phone screen and are closed to other roles', async () => {
  const slot = slotId('2098-01-15 09:00')
  const request = sql(`SELECT id FROM drive_booking_requests WHERE drive_title = 'Stark first'`)
  const pages = [
    [tpo, ['/tpo/slots', '/tpo/slots/new', `/tpo/slots/${slot}`, '/tpo/booking-requests', `/tpo/booking-requests/${request}`]],
    [stark, ['/company/slots', `/company/slots/${slotId('2098-02-10 09:00')}/book`, '/company/booking-requests', `/company/booking-requests/${request}`]],
  ]
  for (const [user, paths] of pages) {
    for (const path of paths) assert.equal(await user.overflowsOnMobile(path), false, path)
  }
  for (const [user, path] of [[stark, '/tpo/slots'], [student, '/company/slots'], [student, '/tpo/booking-requests']]) {
    await user.open(path)
    await user.isAt('/unauthorized')
  }
})

test('no unexpected browser errors', () => assert.deepEqual(app.problems, []))
