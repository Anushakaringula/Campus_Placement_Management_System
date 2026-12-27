import { correctResult } from '../../api/rounds'
import FormAction from '../../components/FormAction'
import SelectField from '../../components/SelectField'
import TextField from '../../components/TextField'
import { FINAL_RESULT_OPTIONS } from '../../utils/rounds'

/** What happens to the application. The backend checks again whether the correction is still possible. */
function effectOf(round, candidate) {
  if (!round.mandatory) return 'This round is optional, so the application does not change.'
  return candidate.status === 'PASSED'
    ? 'This round is mandatory, so the application will end.'
    : 'If you change it to passed, the application is opened again.'
}

/** Corrects one published result. Nothing to show for a candidate without one, or who has withdrawn. */
export default function ResultCorrection({ jobId, round, candidate, onDone, onFailed }) {
  const decided = FINAL_RESULT_OPTIONS.some(([value]) => value === candidate.status)
  if (!decided || candidate.applicationStatus === 'WITHDRAWN') return null

  return (
    <FormAction
      label="Correct"
      ariaLabel={`Correct the result of ${candidate.studentName}`}
      variant="secondary"
      title={`Correct the result of ${candidate.studentName}?`}
      description={`${candidate.studentName} will be told the corrected result. ${effectOf(round, candidate)}`}
      confirmLabel="Correct result"
      success="Result corrected"
      initialValues={{ status: '', reason: '' }}
      validate={({ status, reason }) => ({
        ...(!status && { status: 'Choose the correct result' }),
        ...(!reason.trim() && { reason: 'Enter a reason' }),
      })}
      run={(values) => correctResult(jobId, round.id, candidate, values)}
      onDone={onDone}
      onFailed={onFailed}
    >
      {(field) => (
        <>
          <SelectField
            label="Correct result"
            placeholder="Choose a result"
            options={FINAL_RESULT_OPTIONS.filter(([value]) => value !== candidate.status)}
            {...field('status')}
          />
          <TextField
            label="Reason"
            multiline
            rows={3}
            maxLength={500}
            hint="For your company and the placement office. The student does not see it."
            {...field('reason')}
          />
        </>
      )}
    </FormAction>
  )
}
