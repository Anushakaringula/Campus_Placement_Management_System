# Feature 9: Unified calendar

One page shows everything that has a date: deadlines, drives, rounds, interviews, offers, slots and booking requests. It only reads. To change
something, the user follows the link to the page that already exists for it.

## 1. Who sees what

| Entry | Student | Company | TPO |
| --- | --- | --- | --- |
| Application deadline | Jobs open to students, and jobs they applied to | Own jobs | All |
| Placement drive (a booked slot) | Drives open to students. Ended ones only if they take part | Own | All |
| Recruitment round | Planned rounds of their active applications, and rounds they took part in | Own | All |
| Interview | Own | Own | All |
| Offer deadline | Own, until answered | Own | All |
| Drive slot | Never | Available slots, without the TPO's notes | Available and blocked |
| Booking request (a reserved slot) | Never | Own | All |

A slot has one entry, not two: a reserved slot appears as its request, and a booked slot as its drive.

Never in the calendar: meeting links, unpublished results and feedback. A student sees that a round took place, not how it ended.

## 2. The page

- **Month, week, agenda.** A phone starts with the agenda. The month shows three entries a day and a link to the rest.
- **Previous, next, today.**
- **Filters** by type, and by company for the TPO. Cancelled entries are hidden until "Cancelled entries" is ticked.
- View, day and filters are in the address, so a reload or a shared link shows the same thing.
- **Coming up:** the next five entries within 30 days.
- A click opens the details with the link to the management page.
- Colours never stand alone. Every entry also names its type for screen readers and colour-blind users.

## 3. Conflict warnings

| Warning | When |
| --- | --- |
| Overlaps with … | One student has two rounds, or a round, an interview or a drive, at the same time |
| Same time and place as … | Two interviews with different students start in the same place at the same time |

- An interview has a duration. A round has no end time in the database, so one hour is assumed, and the calendar only warns.
- Two scheduled interviews of one student cannot overlap: since migration V7 the backend and the database refuse it.
- Interviews of a company during its own drive are normal and give no warning.
- A student and the TPO see a conflict between two companies. A company does not: that would tell it where else the student applied.
- Slots and drives cannot overlap at all. An exclusion constraint of the database already prevents it.

## 4. API

| Method | Address | Who |
| --- | --- | --- |
| GET | `/api/students/me/calendar?from=&to=` | Student |
| GET | `/api/company/calendar?from=&to=` | Company |
| GET | `/api/tpo/calendar?from=&to=&companyId=` | TPO |

`from` and `to` are required days, both included, at most 62 days apart. Without a limit one request could read the whole database.

## 5. Important files

| File | Responsibility |
| --- | --- |
| `repository/CalendarRepository` | One query for each kind of viewer |
| `service/CalendarService` | Checks the range and finds conflicts |
| `dto/CalendarEvent` | One shape for all entries |
| `pages/CalendarPage.jsx` | The page of all three roles |
| `components/calendar/` | Grid, agenda, one entry, and the details |
| `utils/calendar.js` | Names, colours and links of the types |
| `utils/dates.js` | Calculating with days, also used by the slot calendar |

## 6. Database

No new table and no migration. A calendar table would be a copy, and a copy can be wrong: a rescheduled interview would need two updates.
Reading the original records means that a change is visible at once. The interview index of migration 012 helps the month query.

## 7. Technical concepts

- **`UNION ALL`** joins the seven kinds of records into one list in one query. `UNION` would also search for duplicates, which cannot exist here.
- **Half-open ranges:** `start >= :from AND start < :dayAfterTo`. With `BETWEEN` an entry at midnight could belong to two days.
- **Indian time everywhere.** Times are stored as `TIMESTAMP` in Indian time, and the page shows them without converting. So a browser in another country shows the same time.
- **"Today" is today in India**, not in the browser.

## 8. Security

- Three separate queries instead of one with a role parameter. Each part names its owner, so a forgotten parameter cannot show somebody else's records.
- The user comes from the login. There is no parameter for a student, and `companyId` works only for the TPO.

## 9. Interview questions

**Why no calendar table?** The dates already exist. A second copy would have to be kept in step by every module.

**How do you handle rescheduling?** There is nothing to handle. The calendar reads the current time of the record.

**Two interviews 10:00 to 11:00 and 11:00 to 12:00: a conflict?** No. The end is not part of the interval.

**Why does the browser filter the types, but the server the dates?** The month is loaded once. Hiding a type must feel instant. The dates decide how much is read.

**Why not a calendar library?** A table with seven columns and three views is about 200 lines. A library would be larger than the rest of the page and would need its own styling.

## 10. Known limitations

- No export to Google Calendar, and no drag and drop.
- The conflict check assumes one hour for a round and looks only at the days shown.
- The page does not update by itself while it is open.
