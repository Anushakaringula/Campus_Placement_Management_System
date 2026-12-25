import { Link, useNavigate } from 'react-router'
import toast from 'react-hot-toast'
import { createCompany } from '../../api/companies'
import Button from '../../components/Button'
import Card from '../../components/Card'
import CompanyFields from '../../components/CompanyFields'
import FormAlert from '../../components/FormAlert'
import PageHeader from '../../components/PageHeader'
import PasswordField from '../../components/PasswordField'
import TextField from '../../components/TextField'
import { buttonClass } from '../../components/buttonStyles'
import { useForm } from '../../hooks/useForm'
import { validateNewCompany } from '../../utils/validation'

const EMPTY = {
  representativeName: '',
  email: '',
  password: '',
  companyName: '',
  website: '',
  industry: '',
  location: '',
  contactPerson: '',
  contactEmail: '',
}

export default function CreateCompanyPage() {
  const navigate = useNavigate()
  const { field, formError, submitting, handleSubmit } = useForm({
    initialValues: EMPTY,
    validate: validateNewCompany,
    onSubmit: async (values) => {
      const company = await createCompany(values)
      toast.success('Company account created')
      navigate(`/tpo/companies/${company.id}`, { replace: true })
    },
  })

  return (
    <>
      <PageHeader title="Create company" description="This creates a login and a company profile together." />
      <form onSubmit={handleSubmit} noValidate className="max-w-3xl space-y-5">
        <FormAlert message={formError} />
        <Card title="Login account" description="Share these details with the representative privately, outside this portal.">
          <div className="grid gap-5 sm:grid-cols-2">
            <TextField label="Representative name" autoComplete="off" {...field('representativeName')} />
            <TextField label="Login email" type="email" autoComplete="off" {...field('email')} />
            <PasswordField
              label="Initial password"
              autoComplete="new-password"
              hint="8 to 64 characters. It is not shown again."
              {...field('password')}
            />
          </div>
        </Card>
        <Card title="Company profile" description="The company can change these details later.">
          <CompanyFields field={field} />
        </Card>
        <div className="flex justify-end gap-3">
          <Link to="/tpo/companies" className={buttonClass('secondary')}>
            Cancel
          </Link>
          <Button type="submit" loading={submitting}>
            Create company
          </Button>
        </div>
      </form>
    </>
  )
}
