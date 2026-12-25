import { withdrawApplication } from '../../api/applications'
import ConfirmAction from '../../components/ConfirmAction'
import { canWithdraw } from '../../utils/applications'

export default function WithdrawButton({ application, className, onDone, onFailed }) {
  if (!canWithdraw(application.status)) return null
  return (
    <ConfirmAction
      label="Withdraw"
      ariaLabel={`Withdraw application for ${application.jobTitle}`}
      variant="secondary"
      className={className}
      title="Withdraw this application?"
      description={`You cannot apply for ${application.jobTitle} at ${application.companyName} again after withdrawing. Interviews still scheduled will be cancelled.`}
      confirmLabel="Withdraw application"
      success="Application withdrawn"
      run={() => withdrawApplication(application.id)}
      onDone={onDone}
      onFailed={onFailed}
    />
  )
}
