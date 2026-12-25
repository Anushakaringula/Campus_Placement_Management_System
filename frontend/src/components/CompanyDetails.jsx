import DetailList from './DetailList'

export default function CompanyDetails({ company }) {
  return (
    <DetailList
      items={[
        ['Company name', company.companyName],
        [
          'Website',
          company.website && (
            <a
              href={company.website}
              target="_blank"
              rel="noopener noreferrer"
              className="text-navy-700 underline underline-offset-4"
            >
              {company.website}
            </a>
          ),
        ],
        ['Industry', company.industry],
        ['Location', company.location],
        ['Contact person', company.contactPerson],
        ['Contact email', company.contactEmail],
        ['Representative', company.representativeName],
        ['Login email', company.loginEmail],
      ]}
    />
  )
}
