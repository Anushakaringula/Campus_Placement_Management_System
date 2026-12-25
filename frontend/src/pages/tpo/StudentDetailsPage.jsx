import { useCallback, useState } from 'react'
import { useParams } from 'react-router'
import { getStudent, verifyStudent } from '../../api/students'
import AsyncContent from '../../components/AsyncContent'
import Button from '../../components/Button'
import Card from '../../components/Card'
import ConfirmAction from '../../components/ConfirmAction'
import DetailList from '../../components/DetailList'
import PageHeader from '../../components/PageHeader'
import TextLink from '../../components/TextLink'
import VerificationBadge from '../../components/VerificationBadge'
import { useFetch } from '../../hooks/useFetch'
import { formatTimestampDate } from '../../utils/format'
import { formatCgpa } from '../../utils/profile'
import ReturnProfileForm from './ReturnProfileForm'

function ReviewCard({ student, onChange, onReload }) {
  const [returning, setReturning] = useState(false)
  const status = student.verificationStatus

  return (
    <Card title="Review" action={<VerificationBadge status={status} />} className="lg:order-last">
      {student.reviewedAt && (
        <p className="text-sm text-slate-700">
          Reviewed by {student.reviewedBy} on {formatTimestampDate(student.reviewedAt)}.
        </p>
      )}
      {status === 'PENDING' && (
        <p className="text-sm text-slate-700">
          Compare these details with the college records yourself. The portal does not check them for you.
        </p>
      )}
      {status === 'VERIFIED' && (
        <p className="mt-2 text-sm text-slate-700">
          The academic details are locked. Return the profile if the student needs to correct them.
        </p>
      )}
      {status === 'REJECTED' && (
        <p className="mt-2 text-sm break-words text-slate-700">
          <span className="font-medium text-slate-900">Reason:</span> {student.rejectionReason}
        </p>
      )}

      {status !== 'REJECTED' && (
        <div className="mt-5 border-t border-slate-200 pt-5">
          {returning ? (
            <ReturnProfileForm
              student={student}
              onDone={(updated) => {
                setReturning(false)
                onChange(updated)
              }}
              onCancel={() => setReturning(false)}
            />
          ) : (
            <div className="flex flex-wrap gap-3">
              {status === 'PENDING' && (
                <ConfirmAction
                  label="Verify"
                  title={`Verify ${student.name}?`}
                  description={`You confirm that you checked roll number ${student.rollNumber}, ${student.branch}, ${student.graduationYear} and CGPA ${formatCgpa(student.cgpa)}. The student can then apply for jobs.`}
                  confirmLabel="Verify profile"
                  success="Profile verified"
                  run={() => verifyStudent(student)}
                  onDone={onChange}
                  onFailed={onReload}
                />
              )}
              <Button variant="secondary" onClick={() => setReturning(true)}>
                Return for correction
              </Button>
            </div>
          )}
        </div>
      )}
    </Card>
  )
}

export default function StudentDetailsPage() {
  const { id } = useParams()
  const request = useFetch(useCallback(() => getStudent(id), [id]))

  return (
    <>
      <TextLink to="/tpo/students" className="mb-4 inline-block text-sm">
        Back to students
      </TextLink>
      <AsyncContent request={request} label="Loading student">
        {(student) => (
          <>
            <PageHeader title={student.name} description={student.rollNumber} />
            <div className="grid items-start gap-5 lg:grid-cols-3">
              <ReviewCard student={student} onChange={request.setData} onReload={request.reload} />
              <Card title="Submitted details" className="lg:col-span-2">
                <DetailList
                  items={[
                    ['Name', student.name],
                    ['Email', student.email],
                    ['Roll number', student.rollNumber],
                    ['Branch', student.branch],
                    ['Graduation year', student.graduationYear],
                    ['CGPA', formatCgpa(student.cgpa)],
                    ['Phone number', student.phoneNumber],
                  ]}
                />
              </Card>
            </div>
          </>
        )}
      </AsyncContent>
    </>
  )
}
