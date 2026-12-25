import TextField from './TextField'

/** Shared by the TPO create form and the company's own profile form. */
export default function CompanyFields({ field }) {
  return (
    <div className="grid gap-5 sm:grid-cols-2">
      <TextField label="Company name" autoComplete="organization" {...field('companyName')} />
      <TextField label="Website" type="url" placeholder="https://" optional {...field('website')} />
      <TextField label="Industry" optional {...field('industry')} />
      <TextField label="Location" optional {...field('location')} />
      <TextField label="Contact person" optional {...field('contactPerson')} />
      <TextField label="Contact email" type="email" optional {...field('contactEmail')} />
    </div>
  )
}
