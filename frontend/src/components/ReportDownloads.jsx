import { useState } from 'react'
import toast from 'react-hot-toast'
import { Download } from 'lucide-react'
import { getReport } from '../api/analytics'
import { getErrorMessage } from '../utils/errors'
import { saveFile } from '../utils/files'
import Button from './Button'
import Card from './Card'

/** reports: [key, name, description] rows. The files use the filters of the page. */
export default function ReportDownloads({ role, reports, filters }) {
  const [loading, setLoading] = useState(null)

  const download = async (report) => {
    setLoading(report)
    try {
      saveFile(await getReport(role, report, filters), `${report.toLowerCase().replaceAll('_', '-')}.csv`)
    } catch (error) {
      if (error.response?.status !== 401) toast.error(getErrorMessage(error))
    } finally {
      setLoading(null)
    }
  }

  return (
    <Card
      title="CSV reports"
      description="They use the filters above and open in any spreadsheet. They contain personal data, so share them with care."
    >
      <ul className="grid gap-x-8 gap-y-4 md:grid-cols-2">
        {reports.map(([key, name, description]) => (
          <li key={key} className="flex items-center justify-between gap-4">
            <div className="min-w-0 text-sm">
              <p className="font-medium text-slate-900">{name}</p>
              <p className="text-slate-500">{description}</p>
            </div>
            <Button
              variant="secondary"
              aria-label={`Download ${name} as CSV`}
              loading={loading === key}
              disabled={loading !== null}
              onClick={() => download(key)}
            >
              {loading !== key && <Download className="size-4" aria-hidden="true" />}
              CSV
            </Button>
          </li>
        ))}
      </ul>
    </Card>
  )
}
