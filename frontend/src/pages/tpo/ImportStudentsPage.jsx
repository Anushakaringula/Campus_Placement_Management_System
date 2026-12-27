import { useState } from 'react'
import { Link } from 'react-router'
import { STUDENT_IMPORT } from '../../api/imports'
import Card from '../../components/Card'
import CsvImport from '../../components/CsvImport'
import PageHeader from '../../components/PageHeader'
import TextLink from '../../components/TextLink'
import { buttonClass } from '../../components/buttonStyles'

const COLUMNS = [
  ['name', true, 'Full name', 'Sample Student One'],
  ['email', true, 'The address the student signs in with. The invitation is sent there.', 'sample.one@example.com'],
  ['roll_number', true, 'Must not exist yet', 'SAMPLE001'],
  ['branch', true, 'The short code of the branch', 'CSE'],
  ['graduation_year', true, 'Four digits', '2027'],
  ['cgpa', true, '0 to 10, with up to 2 decimals', '8.45'],
  ['degree', false, 'BTECH, MTECH, BSC, MSC, BCA, MCA, MBA or OTHER', 'BTECH'],
  ['tenth_percentage', false, '0 to 100, with up to 2 decimals', '92.50'],
  ['pre_degree_qualification', false, 'TWELFTH, PUC or DIPLOMA. Needs a percentage.', 'PUC'],
  ['pre_degree_percentage', false, '0 to 100, with up to 2 decimals', '90.00'],
  ['active_backlogs', false, 'Fill in both backlog columns or neither', '0'],
  ['total_backlogs', false, 'At least as many as the active ones', '0'],
  ['phone_number', false, '10 digits', '9876543210'],
]

const SHOWN = [
  ['name', 'Name'],
  ['email', 'Email'],
  ['roll_number', 'Roll number'],
  ['branch', 'Branch'],
  ['graduation_year', 'Graduation year'],
  ['cgpa', 'CGPA'],
]

const students = (count) => (count === 1 ? '1 student' : `${count} students`)

const CONFIRM = {
  label: ({ valid }) => `Import ${students(valid)}`,
  title: ({ valid }) => `Create accounts for ${students(valid)}?`,
  description: ({ rows, valid }) =>
    `Each one gets an email that explains how to choose a password. ${
      rows.length > valid ? `Rows left out: ${rows.length - valid}. ` : ''
    }The profiles still have to be verified.`,
  success: 'Students imported',
}

export default function ImportStudentsPage() {
  const [result, setResult] = useState(null)

  return (
    <>
      <TextLink to="/tpo/students" className="mb-4 inline-block text-sm">
        Back to all students
      </TextLink>
      <PageHeader
        title="Import students"
        description="Create accounts and academic profiles from a CSV file. Existing accounts and profiles are never changed."
      />
      {result ? (
        <Card title={`${students(result.imported)} imported`}>
          <p className="text-sm text-slate-700">
            They receive an email and choose their own password with &quot;Forgot password&quot;. No password exists before that.
            {result.skipped > 0 && ` Rows left out: ${result.skipped}.`}
          </p>
          <div className="mt-4 flex flex-wrap gap-3">
            <Link to="/tpo/students?verification=PENDING" className={buttonClass()}>
              Review the profiles
            </Link>
            <button type="button" onClick={() => setResult(null)} className={buttonClass('secondary')}>
              Import another file
            </button>
          </div>
        </Card>
      ) : (
        <CsvImport
          path={STUDENT_IMPORT}
          name="student-import"
          limits="Up to 500 students and 1 MB, saved as CSV UTF-8. Delete the sample rows of the template. Never add passwords."
          columns={COLUMNS}
          shown={SHOWN}
          partial
          confirm={CONFIRM}
          onImported={setResult}
        />
      )}
    </>
  )
}
