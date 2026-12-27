# Feature 8: Analytics and CSV reports

The placement office and each company get a page with statistics, and can download the same numbers as CSV files.

## 1. What each number means

A percentage is useless without its denominator, so every one is defined here and on the page ("How these numbers are counted").

| Number | Definition |
| --- | --- |
| Registered students | Academic profiles that match the branch and batch filters |
| Participating companies | Companies with at least one published or closed job, or a drive that was not cancelled |
| Shortlisted | Applications that were **ever** shortlisted, even if they were rejected later |
| Selected | Applications with the status Selected |
| Offers released | All offers that were ever released, whatever happened to them |
| Students with an accepted offer | **Distinct** students. Two accepted offers of one student count once |
| Placed | Follows the active placement policy: from selection, or from an accepted offer |
| **Placement rate** | Placed students ÷ **all** registered students of the same branch and batch |
| **Selection rate** | Selected applications ÷ applications |
| **Acceptance rate** | Accepted offers ÷ (accepted + declined + expired). Waiting and revoked offers are left out |
| **Qualification rate of a round** | Passed ÷ candidates with a published result |
| Highest, average, median package | The best accepted package of each student, so nobody counts twice |
| Eligible but unplaced | Not placed by anybody, and the policy lets the student apply |

**Selections, offers and students are three different things.** One student can have three selections, two offers and one accepted offer.

If there is nothing to divide by, the API returns `null` and the page shows "–". That is not the same as 0%.

### What the filters do

- **Dates** choose applications by the day they were sent, together with everything that followed. So an offer in March belongs to
  its application of January, and a funnel can never have more offers than applications.
- **Company** chooses that company's applications. "Eligible but unplaced" ignores company and dates, because a student is placed or not.
- Lists are limited: months to the last 24, drives to the newest 20.

## 2. API

| Method | Address | Who |
| --- | --- | --- |
| GET | `/api/tpo/analytics` | TPO |
| GET | `/api/tpo/reports/{report}` | TPO |
| GET | `/api/company/analytics` | Company, own jobs only |
| GET | `/api/company/reports/{report}` | Company, own jobs only |

Optional parameters: `companyId`, `branch`, `graduationYear`, `from`, `to`, `jobId`. For a company, `companyId` is always replaced by its own.

| Report | TPO | Company |
| --- | --- | --- |
| `STUDENT_PLACEMENTS`, `UNPLACED_STUDENTS`, `BRANCH_PLACEMENTS`, `COMPANY_RECRUITMENT` | Yes | No |
| `JOB_STATISTICS`, `JOB_APPLICATIONS`, `ROUND_RESULTS`, `OFFERS` | Yes | Own jobs |

Round results contain only published rounds and never the internal feedback.

## 3. Important files

| File | Responsibility |
| --- | --- |
| `repository/AnalyticsRepository` | All SQL. The `FACTS` part gives one row for each chosen application, and everything is counted from it |
| `service/AnalyticsService` | Turns the filters into parameters, decides which company, and reads everything from one snapshot |
| `service/Csv` | Writes CSV safely |
| `controller/AnalyticsController` | The four addresses |
| `pages/tpo/AnalyticsPage.jsx`, `pages/company/AnalyticsPage.jsx` | The pages. They load only when somebody opens them |
| `components/BarChart.jsx` | A small wrapper around Chart.js |
| `components/ReportDownloads.jsx` | The download buttons. They send the filters of the page |

## 4. Database (migration 012)

Three indexes, and no change to a table or row. They were added only after measuring with 100,000 applications and 40,000 interviews:

| Query | Before | After |
| --- | --- | --- |
| Applications of one company | 15 ms | 1.4 ms |
| Interviews of one month (calendar) | 6 ms | 0.8 ms |
| Interviews of one application | 2 ms | 0.05 ms |

With 102,000 applications the whole TPO page takes about 2.5 seconds, and the 8 MB report of all applications about 1 second.

## 5. How it works

- **PostgreSQL counts, Java does not.** One query with `count(*) FILTER (WHERE …)` replaces loading thousands of objects.
- **No N+1 queries.** The number of queries is the same for 10 and for 10,000 students.
- **One snapshot.** The transaction uses `REPEATABLE READ`. Without it, an application sent between two queries could make the
  numbers of one page contradict each other.
- **Money is `NUMERIC` in SQL and `BigDecimal` in Java.** `double` cannot store 0.1 exactly. The median uses `percentile_disc` from both ends,
  because `percentile_cont` calculates with `double`.
- **Reports are read in blocks of 500 rows**, so the rows are not kept as objects. The finished file is in memory.

## 6. Security

- **CSV formula injection.** A spreadsheet runs a cell that starts with `=`, `+`, `-` or `@`. A student could register with the name
  `=HYPERLINK(…)` and attack whoever opens the report. `Csv.safe` puts an apostrophe in front, so the cell is only text.
- A company cannot see others: its id comes from the login, and `companyId` in the address is ignored.
- All values are bound parameters. The report name is an enum, so no text of a user becomes SQL.

## 7. Interview questions

**Why SQL and not JPA for this?** JPA is made for loading and changing objects. Here nothing is changed and thousands of rows become a few
numbers. JPQL has no `percentile_disc` and only limited support for such queries.

**Why is the average of the branches not the overall placement rate?** Branches have different sizes. A branch with 5 students would count as much as one with 200.

**Why the best package per student?** With two accepted offers a student takes one job. Counting both would raise the average.

**Mean or median?** One package of ₹50 lakh raises the average for everybody. The median shows what a typical student gets.

**Why not cache the results?** 2.5 seconds with 100,000 applications is fine for a page that few people open. A cache could show old numbers. A materialized view would be the next step.

**When does an index not help?** When a query reads most of the table. That is why only three were added, after measuring.

## 8. Known limitations

- The start page (dashboard) still counts selected students. The analytics page follows the policy.
- Old applications that were shortlisted before the audit log existed and have no interview or round count as not shortlisted.
- Eligibility counts use the student's details of today, not of the day of the application.
