# Feature 4: Resume and document management

Students upload PDF resumes and choose one for each application. The company and the placement office read exactly the
version that was submitted.

## 1. What it does

| Who | Can |
| --- | --- |
| Student | Upload, preview, download, choose a default, delete unused versions, and see which version each application has |
| Company | Preview and download the resume of applicants for its own jobs |
| TPO | Preview and download it from the application details |

**Rules**

| Rule | Reason |
| --- | --- |
| Every upload is a new version (1, 2, 3 ...). A file is never replaced | An application must keep what was really submitted |
| A version number is never used again | "Version 3" in the audit log always means the same file |
| The first resume becomes the default. Later the student decides | The form for applying can choose it in advance |
| A submitted resume cannot be deleted, not even after a withdrawal | The company has already worked with it |
| The default cannot be deleted while others exist | The student should choose the next default, not the system |
| At most 10 unused resumes. Submitted ones do not count | Limits the disk space, but never blocks a student for good |
| The same file is saved once | A repeated request creates no second version |

**Older applications** with a link keep it, and a student can still enter a link instead of choosing a resume. An application
has an uploaded resume, or a link, or neither.

## 2. Database (migration 007)

| Change | Meaning |
| --- | --- |
| New table `resumes` | Version, file name, size, SHA-256, storage key, default, upload time |
| New table `pending_file_deletions` | Files that have to be deleted from the storage, and when |
| `students.last_resume_version` | The last number given out. Starts at 0 |
| `applications.resume_id` | The submitted version. Empty for older applications |

**What the database itself guarantees**

| Constraint | Prevents |
| --- | --- |
| Foreign key `(resume_id, student_id)` | Submitting another student's resume, and deleting a submitted one |
| Unique index on `student_id WHERE is_default` | Two defaults |
| Unique `(student_id, version)` and `(student_id, sha256)` | Double numbers and double files |
| `chk_application_one_resume` | A resume and a link at once |

The files are not in the database. It would become large and slow to back up, and cloud storage is made for files.

### Running it

From `backend/`, with the backend stopped:

```bash
# 1. Backup
pg_dump -h localhost -U placement_user campus_placement > ~/campus_placement_backup_before_007.sql

# 2. Migrate (005 and 006 must have been run before)
psql -h localhost -U placement_user -d campus_placement -v ON_ERROR_STOP=1 -f db/migrations/007_resumes.sql

# 3. Check
psql -h localhost -U placement_user -d campus_placement -c "\d resumes" -c "\d applications"
```

No saved value changes. The commands to undo it are at the end of the script. They forget every uploaded resume.

If the new backend starts before the migration, it stops with a `missing table` or `missing column` message.

## 3. API

| Method and path | Role | Result |
| --- | --- | --- |
| `GET /api/students/me/resumes` | Student | All versions, newest first, with the number of applications |
| `POST /api/students/me/resumes` | Student | Uploads the form field `file`. Optional `makeDefault=true` |
| `PATCH /api/students/me/resumes/{id}/default` | Student | Makes it the default |
| `DELETE /api/students/me/resumes/{id}` | Student | 204, or 409 if it was submitted or is the default |
| `GET /api/students/me/resumes/{id}/file` | Student | The PDF |
| `GET /api/company/applications/{id}/resume` | Company | The PDF submitted with this application |
| `GET /api/tpo/applications/{id}/resume` | TPO | The same |
| `POST /api/jobs/{id}/apply` | Student | Now also takes `{ "resumeId": 5 }` instead of `resumeUrl` |

| Status | When |
| --- | --- |
| 400 | Not a PDF, damaged, protected, with scripts, or no file |
| 404 | It does not exist, or belongs to someone else |
| 409 | Same file again, too many, submitted, or default |
| 413 | Larger than 5 MB |
| 422 | The student has no profile yet |
| 503 | The storage is not working |

The company and TPO endpoints take the id of the **application**. Nobody but the student can ask for a resume by its own id.

## 4. How it works

### Uploading

A database transaction can be rolled back. A file cannot. So something must remember every file that might be left over:

```mermaid
sequenceDiagram
    participant S as ResumeService
    participant D as PostgreSQL
    participant F as FileStorage
    S->>S: check name, content and SHA-256
    Note over S,D: transaction 1: note the new key in pending_file_deletions, due in 1 hour
    S->>F: store the file
    Note over S,D: transaction 2: remove the note, save the resume, write the audit record
```

| What goes wrong | Result |
| --- | --- |
| The storage fails | No resume is saved. The note is due at once |
| Transaction 2 fails | Both parts are rolled back, so the note is still there and the file is deleted |
| The application stops at any point | The note is still there. The file is deleted after an hour |
| The upload takes longer than an hour | Transaction 2 finds no note and fails, instead of saving a resume without a file |

Deleting works the other way round: the same transaction deletes the resume and writes the note. The file goes after the commit, so
a rollback never loses a file. A background task works through the notes every minute, and tries again after
10 minutes if the storage fails.

| Class | Job |
| --- | --- |
| `ResumeService` | Rules, versions, default, access |
| `PdfCheck` | Looks at the content |
| `StoredFiles` | The notes, and deleting what is due |
| `FileStorage` | Interface: `store`, `open`, `delete` |
| `LocalFileStorage` | Files in a folder |
| `FileCleanupWorker` | Runs the deletion every minute |

### Storage keys

A key looks like `resumes/0f8fad5b-d9cb-469f-a165-70867728950e.pdf`. It is random and never contains anything the user typed. The
student's file name is only a label. `LocalFileStorage` also refuses every key of another form, and every path outside its folder.
A new file is first written under a temporary name and then renamed, so nobody can read half a file.

### Preview and download

A normal link cannot send the login token. The page loads the file with Axios, turns it into a Blob and shows it in the
browser's own PDF viewer. The Blob's address works only in that tab and is released when the preview closes.

The company sees the file name `ROLLNUMBER-resume.pdf`. The student's own name could be private, for example `for-other-company.pdf`.

## 5. Checking files, and what is not checked

| Checked | How |
| --- | --- |
| Size | While it arrives, at most 5 MB |
| File name | Must end with `.pdf`. Folders and invisible characters are removed |
| Really a PDF | Starts with `%PDF-1.x` or `%PDF-2.x` and has `%%EOF` near the end |
| Password | Refused, because the company could not open it |
| Scripts, starting programs, attached files | Refused if they are visible in the file |

The type sent by the browser is ignored, because anybody can set it.

**This is not malware scanning.**

- Parts of a PDF can be compressed. A script inside them is not found.
- A PDF can attack a mistake in an old PDF reader without any script.
- The structure is not fully read, so a broken PDF can pass if its start and end look right.

What limits the damage: the server only stores the bytes and never opens them, a file is always sent as
`application/pdf` with `nosniff`, and browsers show PDFs in a protected viewer. A downloaded file opened in another program has
only that program's protection.

**For real use:** run the free scanner ClamAV next to the backend. A new resume would start with the status "being checked", and
could be submitted only after a clean result. The upload already goes through one method, so there is one place to add it.

## 6. Cloud storage

**Why it is needed online:** many hosting services delete local files at each deployment or restart, and two copies of the backend would
each have their own folder. So online the files are in a private bucket of Supabase Storage, and locally in a folder.

Only one class was new, `SupabaseFileStorage`, chosen with `STORAGE_TYPE=supabase`. Services, controllers, database and frontend are the same.

- The bucket is **private**, and the backend refuses to start with a public one.
- The browser never gets an address of the bucket. Every file goes through the backend, which checks the user first.
- The secret key stays on the server. It opens the whole Supabase project, so the project holds nothing else.
- An upload never replaces a file, and deleting twice is harmless. The keys are checked before they become part of an address.
- The class uses Java's own HTTP client, so there is no new dependency. The timeouts are 10 and 30 seconds.

**To move local files into the bucket**, upload them with the same keys, such as `resumes/….pdf`. The database needs no change, because it holds only keys.

**Later, if there is much traffic:** the backend can check the access and then return a presigned URL, which lets the browser
load the file from the cloud directly for a few minutes. The disadvantage is that such a link works for anybody who has it.

## 7. Security and concurrency

- The folder is not published by any web server. Every file goes through a controller that checks role and owner.
- Every query contains the user from the token. Another company's application gives 404.
- Files are sent with `Cache-Control: no-store`, so they do not stay in the browser cache of a shared computer.
- The audit log records uploads, changes of the default and deletions with the version number. It never has a content, file name or
  storage key.
- **Two uploads at once:** the student row is locked, so they get different numbers and there is one default.
- **Deleting while applying:** applying holds a shared lock on the same row. The deletion waits and is then refused. The foreign key
  would refuse it too.
- The lock order of the project is unchanged: the student always comes first. No lock is held while a local file is written.

## 8. Concepts used

| Concept | Where | In simple words |
| --- | --- | --- |
| `MultipartFile` | `StudentResumeController` | A file sent by a browser form |
| Interface and one implementation | `FileStorage` | The rest of the code does not know where files are |
| `@ConditionalOnProperty` | `LocalFileStorage` | A setting decides which class is used |
| Compensation | `StoredFiles` | "Undo later" for things a rollback cannot undo |
| `TransactionTemplate` | `ResumeService.upload` | Two short transactions in one method, with slow work in between |
| Composite foreign key | `fk_application_resume` | Two columns must match the same row |
| Partial unique index | `unique_default_resume` | Unique only among the defaults |
| SHA-256 | Same file twice | A fingerprint of the content |
| Magic number | `PdfCheck` | The first bytes tell the real type of a file |
| Path traversal | `LocalFileStorage` | An attack with names such as `../../etc/passwd` |
| Atomic move | `LocalFileStorage.store` | The file appears complete or not at all |
| Blob and object URL | `ResumePreview` | A file in the browser's memory with a temporary address |

## 9. Tests

| Where | What |
| --- | --- |
| `PdfCheckTest` | Contents and file names, accepted and refused |
| `LocalFileStorageTest` | Storing, reading, deleting, file permissions, dangerous keys |
| `ResumeApiTest` | Versions, default, limits, applying, links, access of every role, audit, storage failures, crash, cleanup, simultaneous requests |
| `e2e/resumes.test.mjs` | Upload with progress, history, preview, download, applying, reading as each role, errors, phone layout |

```bash
cd backend && ./scripts/test-isolated.sh
cd ../e2e && ./run.sh          # after the first one has finished
```

Test files are kept in `backend/target/` or a temporary folder, never in your storage folder.

## 10. Try it by hand

1. Run the migration, then start the backend and frontend.
2. As a **student** with a verified profile, open "My resumes" and upload a PDF. It is version 1 and the default.
3. Rename a text file to `test.pdf` and upload it. It is refused.
4. Upload a second PDF. Preview it, download it, and make it the default.
5. Open a job. The default is already chosen. Choose version 1 and apply.
6. Open the application: it shows version 1. In "My resumes", version 1 has no Delete button any more.
7. As the **company**, open the applicants. Preview and download the resume. The name contains the roll number.
8. As **another company**, open the address of that application. It is not found.
9. As the **TPO**, open the application under "Placement tracking" and preview the resume. Then filter the audit log by "Resume".
10. Open an **older application** with a link. The link still works.
11. Look into `backend/storage/resumes`, and delete an unused resume in the browser. Its file disappears within about a minute. `git status`
    does not list the folder.

## 11. Known limitations

- No malware scanning. See section 5.
- Only PDF, and only resumes. Other documents could use `StoredFiles` and `FileStorage` with a table of their own.
- A database backup does not contain the files. Copy the storage folder at the same time.
- Files are not encrypted on the local disk.
- Previews and downloads are not recorded in the audit log.
- Some phone browsers cannot show a PDF inside a page. Download works there.
- A company keeps access to the resume of a withdrawn or rejected applicant, as it did with links.
- There is no way to erase a submitted resume, for example when a student leaves. That needs a rule from the placement office first.
- If somebody deletes a file from the folder by hand, the page says that it is missing. Nothing can restore it but a backup.

## 12. Interview questions

1. **Why are the files not in PostgreSQL?**
   They would make the database and its backups large. The database keeps what it is good at: details, relations and rules.
2. **How do you keep a file and a database row consistent?**
   They cannot share a transaction. Before a file is stored, its key is noted for deletion. The note disappears in the same
   transaction that saves the row, so whatever fails, either both exist or the file is removed later.
3. **Why not just delete the file in a `catch` block?**
   That does nothing if the application crashes between the two steps.
4. **Why is the file deleted after the commit and not before?**
   After a rollback the resume would still exist, but its file would be gone.
5. **How do you prevent path traversal?**
   The path never contains user input. The key is random, its form is checked, and the final path must be inside the folder.
6. **How do you know that a file is a PDF?**
   By its first bytes, not by its name or the type the browser sends. That does not prove that it is harmless.
7. **How does an application keep the exact version?**
   Files never change, and the application points to one version. A foreign key prevents its deletion.
8. **Why does the foreign key have two columns?**
   So the database itself guarantees that the resume belongs to the student who applied.
9. **Why does the company use the application id and not the resume id?**
   Access comes from the application. With resume ids, each check would have to find out whether any application allows it.
10. **What changes for the cloud?**
    One class behind `FileStorage` and a setting. Local files would have to be copied with the same keys.
11. **What is a presigned URL, and why not use it now?**
    A link to a private cloud file that works for a short time. It takes load off the backend, but anybody who has the link can use it.
12. **Why does an error need special code when downloading a Blob?**
    Axios then delivers the JSON error as a Blob too, so it has to be read as text first.
