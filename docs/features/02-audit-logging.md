# Feature 2: Audit logging

The placement office can see who did what, on which record, what it was before and after, and when.

## 1. What it does

| Module | Recorded actions |
| --- | --- |
| Student review | Verified, returned for correction, sent for review again |
| Companies | Account created, profile updated |
| Jobs | Created, updated, published, closed |
| Drive slots | Created, updated, blocked, unblocked |
| Booking requests | Requested, approved, rejected, cancelled |
| Placement drives | Created, updated, rescheduled, started, completed, cancelled |
| Applications | Submitted, shortlisted, selected, rejected, withdrawn, reopened after a corrected result |
| Interviews | Scheduled, changed, completed, cancelled |
| Resumes | Uploaded, made the default, deleted |
| Recruitment rounds | Added, updated, deleted, reordered, opened, skipped, results saved, results published, cancelled, result corrected |
| Offers | Released, accepted, declined, revoked, expired |
| Placement policy | Changed |

The TPO opens **Audit log** in the menu to search, filter by record type, action, role and dates, sort, and turn pages.
A record's page shows the changed fields before and after, and links to the full history of the same record.

**Not recorded:** logins, registrations, password resets, views, a student's edits to a profile that is not verified
yet, phone numbers and skills.

## 2. Database (migration 005)

One new table, `audit_logs`. No existing table changes.

| Column | Meaning |
| --- | --- |
| `occurred_at` | Local time in India |
| `actor_id`, `actor_name`, `actor_role` | Who did it. Name and role are copies from that moment. Since migration 010, `actor_id` and `actor_role` are empty and the name is "System" when nobody did it, such as an offer that expired |
| `action` | For example `JOB_PUBLISHED` |
| `resource_type`, `resource_id`, `resource_label` | What was affected, with a readable name such as "SDE (Company A)" |
| `previous_state`, `new_state` | JSONB with only the changed fields. `previous_state` is NULL for something new |

**Design decisions**

| Decision | Reason |
| --- | --- |
| No foreign keys | History must not depend on other rows. If a user or job is ever removed, its history stays readable |
| Name and role are copied | A later rename must not rewrite the past |
| JSONB instead of columns | Each kind of record has different fields. One table can hold them all |
| No CHECK on `action` | A new module adds a Java enum value and needs no migration |
| Trigger against changes | Protects the table even from a bug or a careless `DELETE` in `psql` |

**Indexes**

| Index | Used for |
| --- | --- |
| `(occurred_at, id)` | The list, newest or oldest first, and date ranges |
| `(action, occurred_at, id)` | One kind of action, especially a rare one |
| `(resource_type, resource_id, occurred_at, id)` | The history of one record |

Tried with 200,000 rows on the test server: the first page and the filters used an index and took less than 1 ms. A
text search that finds nothing has to read every row and took about 50 ms. Every index also makes each insert a little slower, so
there is none for the role, which has only three values.

### Running it

From `backend/`, with the backend stopped:

```bash
# 1. Backup
pg_dump -h localhost -U placement_user campus_placement > ~/campus_placement_backup_before_005.sql

# 2. Migrate
psql -h localhost -U placement_user -d campus_placement -v ON_ERROR_STOP=1 -f db/migrations/005_audit_logs.sql

# 3. Check. It should list the columns, three extra indexes and one trigger.
psql -h localhost -U placement_user -d campus_placement -c "\d audit_logs"
```

The log starts empty. Earlier actions were never recorded, so none are made up. The commands to undo it are at the end of the
script, and they delete the whole history.

If the new backend starts before the migration, it stops with `missing table [audit_logs]`.

## 3. API

Both need the TPO role. No endpoint adds, changes or deletes a record.

| Method and path | Result |
| --- | --- |
| `GET /api/tpo/audit-logs` | One page of records, without the states |
| `GET /api/tpo/audit-logs/{id}` | One record with its states. 404 if it does not exist |

All parameters of the list are optional and can be combined:

| Parameter | Meaning |
| --- | --- |
| `search` | Part of the person's name or the record's label. Capital letters do not matter |
| `resourceType`, `resourceId` | One kind of record, or one record |
| `action`, `role` | Exact values |
| `from`, `to` | Dates such as `2026-12-25`. Both days are included |
| `sort` | `NEWEST` (default), `OLDEST`, `ACTOR`, `ACTION` |
| `page`, `size` | The first page is 0. The size is 20 by default and at most 100 |

A wrong value returns 400 with a message for that parameter.

```json
{
  "id": 42,
  "occurredAt": "2026-12-25T10:15:30.123456",
  "actorId": 3,
  "actorName": "Asha",
  "actorRole": "TPO",
  "action": "STUDENT_RETURNED",
  "resourceType": "STUDENT",
  "resourceId": 17,
  "resourceLabel": "Ravi (B200001)",
  "previousState": { "status": "VERIFIED" },
  "newState": { "status": "REJECTED", "reason": "Check CGPA" }
}
```

## 4. How it works

```mermaid
sequenceDiagram
    participant C as Controller
    participant S as JobService
    participant A as AuditService
    participant D as PostgreSQL
    C->>S: publishJob(userId from the JWT, jobId)
    Note over S,D: transaction starts
    S->>D: SELECT job FOR UPDATE
    S->>S: check the rules, change the status
    S->>A: recordStatus(userId, JOB_PUBLISHED, ...)
    A->>D: INSERT INTO audit_logs
    S->>D: UPDATE jobs
    Note over S,D: commit saves both, rollback removes both
```

1. The service locks the row, then copies the state it is about to replace.
2. It makes the change.
3. It calls `AuditService`, which compares both states and saves only the fields that differ. If nothing differs, for
   example when a form is saved without edits, nothing is recorded.

**Example.** A company changes only the salary of a draft job:

```java
AuditState before = auditState(job);
updateFields(job, request);
auditService.recordChange(userId, AuditAction.JOB_UPDATED, jobId, auditLabel(job), before, auditState(job));
```

The record contains `{"salary": 900000}` and `{"salary": 950000}`, not the whole job.

**One request can write several records.** Selecting a student also cancels the interviews still scheduled. Each of
them gets its own record with the reason, so the history of an interview explains itself. Approving a booking records
the approval and the new drive. Reserving or releasing a slot is part of the booking or drive action, so it has no record of its own.

### Why not Spring AOP?

AOP could run code around every method with an annotation, without a call in each service. It was considered and not used:

| | Explicit call (used) | AOP |
| --- | --- | --- |
| Previous state | The service has the locked row | The aspect would have to load it separately, possibly before the lock |
| Several records for one request | One more call | Hard to express |
| What is recorded | Listed field by field | Easy to save a whole argument, such as a request with a password |
| Order with the transaction | Clear from the code | Depends on the order of the aspects |
| Cost | A few lines in each method, and one can be forgotten | Less code |

## 5. Adding audit records in a new module

1. Add the actions to `AuditAction`, and a new kind of record to `AuditResource`.
2. In the service, inside `@Transactional` and after locking and changing the row, call one of:

   | Method | For |
   | --- | --- |
   | `recordCreated` | Something new |
   | `recordStatus` | Only the status changed |
   | `recordChange` | Anything else |

3. Add the labels to `frontend/src/utils/audit.js`. The filters and the details page then work without other changes.
4. Test it like `AuditLogApiTest`: the record after success, and none after a refusal.

Use `withHidden` for private values. Never rename an `AuditAction`, because old rows contain its name.

## 6. Concepts used

| Concept | Where | In simple words |
| --- | --- | --- |
| `Propagation.MANDATORY` | `AuditService` | "Join the caller's transaction, and fail if there is none" |
| `REQUIRES_NEW` (not used) | | Would save the record even if the change is rolled back later: a false record |
| `@Immutable` | `AuditLog` | Hibernate never writes an UPDATE for it |
| Restricted repository | `AuditLogRepository` | Extends `Repository`, so methods such as `delete` do not exist |
| Specification | `AuditService.matching` | Builds the WHERE clause from the chosen filters. Values are always bound parameters |
| `Page` and `Pageable` | Search | One query for the page and one for the total |
| JSONB mapping | `@JdbcTypeCode(SqlTypes.JSON)` | A Java `Map` is saved as JSON |
| Statement-level trigger | Migration 005 | Runs once for each UPDATE, DELETE or TRUNCATE and raises an error |
| Pattern matching `switch` | `AuditState.simple` | Accepts known simple types and refuses everything else |
| State in the address | `AuditLogsPage` | Filters survive a refresh and the Back link |
| Debouncing | `AuditLogsPage` | The search waits 300 ms after the last letter |

## 7. Security and concurrency

- `SecurityConfig` allows only `GET` for the TPO. Every other method is refused, even for the TPO.
- The actor always comes from the token.
- **What is never saved:** passwords, tokens and secrets. `AuditState` refuses field names that contain these words, and
  it refuses whole objects.
- **What is saved only as "Hidden":** meeting links, resume links and interview feedback.
- Academic details are left out, because an audit record can never be corrected or erased. Business contacts and
  the login email of a company are included.
- In a search, `%` and `_` are treated as normal characters.
- **Two people decide at once:** the row lock makes them run one after the other. Only the winner writes a record, and its
  previous state is the one that was really replaced.
- **If the audit record cannot be saved, the change is refused too.** An unrecorded change is treated as worse than a
  failed request.
- The trigger stops accidents, not the database owner, who could remove it. A larger system would also send the log
  to a separate server or use a database user without that right.

**Also changed:** an address with an id that is not a number, such as `/api/tpo/audit-logs/abc`, now returns 400 with a
message for every endpoint.

## 8. Tests

| Where | What |
| --- | --- |
| `AuditStateTest` | Comparing, hiding, shortening, and refusing secrets and whole objects |
| `AuditLogApiTest` | Records of every module, refused and rolled-back actions, concurrent decisions, append-only, roles, filters, sorting, pages |
| `e2e/audit.test.mjs` | The pages in a browser, and phone layout |

```bash
cd backend && ./scripts/test-isolated.sh
cd ../e2e && ./run.sh          # after the first one has finished
```

## 9. Try it by hand

1. Run the migration, then start the backend and frontend.
2. As the **TPO**, open "Audit log". It is empty.
3. As a **company**, create a draft job, change its salary and publish it.
4. As the **TPO**, reload the log. Open "Job updated": only the salary is listed, before and after.
5. Choose "Full history of this record" to see all three actions.
6. Return a student's profile with a reason, then open the record. It shows both statuses and the reason.
7. As the company, try to publish a job without a deadline. It is refused, and the log has no new record.
8. Try the record type, action, role and date filters, the search and the sorting. Open a record and go back: the filters are still there.
9. As a **student**, open `/tpo/audit-logs`. Access is refused.
10. In `psql`, run `DELETE FROM audit_logs;`. The database answers `audit_logs is append-only: DELETE is not allowed`.

## 10. Known limitations

- It starts with migration 005. Earlier actions are unknown.
- The search has no index, so it becomes slower as the table grows. PostgreSQL's `pg_trgm` extension could fix that later.
- Records are never deleted, so the table only grows. There is no archive yet.
- Text longer than 300 characters is shortened in a record.
- Editing a company profile takes no row lock, as before. If the same company saved two edits at the same instant, the second
  record could show an older previous value.
- Changes made directly in SQL, such as creating the first TPO, are not recorded.
- The IP address and browser are not recorded.

## 11. Interview questions

1. **Why save the audit record in the same transaction?**
   Otherwise a rollback could leave a record of something that never happened, or a change could have no record.
2. **What does `Propagation.MANDATORY` add?**
   It turns a forgotten `@Transactional` into an immediate error instead of a record that is saved alone.
3. **Why not `REQUIRES_NEW`?**
   It commits separately, so the record would survive a rollback of the real change. It suits logs of failed attempts.
4. **Why not AOP?**
   The record needs the previous state read under the lock. Only the service has that. See the comparison above.
5. **How is it append-only?**
   Three layers: no endpoint, no repository method, and a trigger. The first two prevent mistakes in Java, the last one
   also covers SQL.
6. **Could a database administrator still change it?**
   Yes, by removing the trigger. Preventing that needs a separate system or restricted database users.
7. **Why are there no foreign keys?**
   A foreign key would either block deleting a user or delete the history with them.
8. **Why add the id to each sort order?**
   Two records can have the same time. Without a unique last column, a row could appear on two pages or on none.
9. **What is the weakness of page numbers?**
   New records move older ones down between two requests, and very high page numbers are slow. Keyset pagination
   ("records before id 500") avoids both.
10. **How do you make sure a password never gets in?**
    Fields are named one by one, whole objects are refused, suspicious names are refused, and a test searches the
    saved rows for the password.
11. **Why compare 8.5 and 8.50 specially?**
    `BigDecimal.equals()` treats them as different, so every saved form would look like a change.
