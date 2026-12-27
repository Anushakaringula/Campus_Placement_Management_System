import { useId, useState } from 'react'
import { Download, SearchX } from 'lucide-react'
import { confirmImport, getImportProblems, getImportTemplate, previewImport } from '../api/imports'
import { getErrorMessage } from '../utils/errors'
import { saveFile } from '../utils/files'
import Badge from './Badge'
import Button from './Button'
import Card from './Card'
import ConfirmAction from './ConfirmAction'
import DataTable from './DataTable'
import EmptyState from './EmptyState'
import FormAlert from './FormAlert'
import SelectFilter from './SelectFilter'
import StatList from './StatList'

const MAXIMUM_BYTES = 1024 * 1024

/** The result appears below the long list of columns. */
const scrollTo = (element) => element?.scrollIntoView({ block: 'start' })

const STATUSES = {
  VALID: ['Valid', 'success'],
  UNCHANGED: ['No change', 'neutral'],
  DUPLICATE: ['Duplicate', 'warning'],
  INVALID: ['Invalid', 'danger'],
}

/**
 * Upload, preview, confirm. Only the confirmation saves something.
 * columns: [name, required, description, sample] rows that explain the file.
 * shown: [column, heading] pairs of the preview table.
 * partial: valid rows can be saved while others have problems.
 * confirm: { label(preview), title(preview), description(preview), success }.
 */
export default function CsvImport({ path, name, limits, columns, shown, partial, confirm, onImported }) {
  const id = useId()
  const [file, setFile] = useState(null)
  const [preview, setPreview] = useState(null)
  const [filter, setFilter] = useState('')
  const [error, setError] = useState('')
  // 'template', 'check' or 'problems' while that request runs.
  const [busy, setBusy] = useState('')

  const run = async (action, work) => {
    setBusy(action)
    setError('')
    try {
      await work()
    } catch (failure) {
      if (failure.response?.status !== 401) setError(getErrorMessage(failure))
    } finally {
      setBusy('')
    }
  }

  const choose = (event) => {
    setFile(event.target.files[0] ?? null)
    // An old preview must never stand next to a new file.
    setPreview(null)
    setError('')
  }

  const check = () =>
    run('check', async () => {
      setPreview(null)
      setFilter('')
      setPreview(await previewImport(path, file))
    })

  const submit = (event) => {
    event.preventDefault()
    if (!file) setError('Choose a CSV file')
    else if (file.size > MAXIMUM_BYTES) setError('The file must be 1 MB or smaller')
    else check()
  }

  const download = (action, load, fileName) => run(action, async () => saveFile(await load(), fileName))

  const problems = preview ? preview.invalid + preview.duplicate : 0
  const canConfirm = preview && preview.valid > 0 && (partial || problems === 0)
  const rows = (preview?.rows ?? []).map((row) => ({ ...row, id: row.row })).filter((row) => !filter || row.status === filter)

  const previewColumns = [
    { heading: 'Row', align: 'right', render: (row) => row.row },
    {
      heading: 'Check',
      render: (row) => (
        <div className="max-w-md space-y-1 whitespace-normal">
          <Badge tone={STATUSES[row.status][1]}>{STATUSES[row.status][0]}</Badge>
          {[...row.problems, row.note].filter(Boolean).map((text) => (
            <p key={text} className="min-w-56 text-xs break-words text-slate-600">
              {text}
            </p>
          ))}
        </div>
      ),
    },
    ...shown.map(([column, heading]) => ({
      heading,
      render: (row) =>
        row.values[column] ? (
          <span className="block max-w-xs truncate">{row.values[column]}</span>
        ) : (
          <span className="text-slate-500">Empty</span>
        ),
    })),
  ]

  return (
    <div className="space-y-5">
      <Card
        title="1. Prepare the file"
        description={limits}
        action={
          <Button
            variant="secondary"
            className="shrink-0"
            loading={busy === 'template'}
            disabled={busy !== ''}
            onClick={() => download('template', () => getImportTemplate(path), `${name}-template.csv`)}
          >
            {busy !== 'template' && <Download className="size-4" aria-hidden="true" />}
            Template
          </Button>
        }
      >
        <div className="-m-5">
          <DataTable
            label="Columns of the file"
            columns={[
              { heading: 'Column', render: (row) => <code className="text-xs">{row.id}</code> },
              { heading: 'Needed', render: (row) => (row.required ? 'Required' : 'Optional') },
              { heading: 'Meaning', render: (row) => <p className="max-w-lg min-w-56 whitespace-normal">{row.text}</p> },
              { heading: 'Example', render: (row) => row.sample },
            ]}
            rows={columns.map(([column, required, text, sample]) => ({ id: column, required, text, sample }))}
          />
        </div>
      </Card>

      <Card title="2. Check the file" description="Nothing is saved yet.">
        <form onSubmit={submit} noValidate className="space-y-4">
          <FormAlert message={error} />
          <div className="flex flex-wrap items-end gap-3">
            <div className="min-w-0 grow">
              <label htmlFor={id} className="block text-sm font-medium text-slate-700">
                CSV file
              </label>
              <input
                id={id}
                name="file"
                type="file"
                accept=".csv,text/csv"
                onChange={choose}
                disabled={busy !== ''}
                className="mt-1.5 block w-full rounded-md border border-slate-300 text-sm text-slate-700 file:mr-3 file:border-0 file:bg-slate-100 file:px-3 file:py-2 file:text-sm file:font-medium file:text-slate-700"
              />
            </div>
            <Button type="submit" loading={busy === 'check'} disabled={busy !== ''}>
              Check file
            </Button>
          </div>
        </form>
      </Card>

      {preview && (
        <section ref={scrollTo} aria-label="Preview" className="scroll-mt-20 rounded-lg border border-slate-200 bg-white shadow-xs">
          <div className="space-y-4 border-b border-slate-200 p-5">
            <h2 className="text-sm font-semibold text-slate-900">3. Review and confirm</h2>
            <StatList
              items={[
                ['Rows', preview.rows.length],
                ['Valid', preview.valid],
                ...(preview.unchanged > 0 ? [['No change', preview.unchanged]] : []),
                ['Duplicate', preview.duplicate],
                ['Invalid', preview.invalid],
              ]}
            />
            <div className="flex flex-wrap items-center gap-3">
              {canConfirm ? (
                <ConfirmAction
                  label={confirm.label(preview)}
                  title={confirm.title(preview)}
                  description={confirm.description(preview)}
                  confirmLabel="Save now"
                  success={confirm.success}
                  run={() => confirmImport(path, file, preview.fingerprint)}
                  onDone={onImported}
                  // Usually somebody changed a record meanwhile. The new preview shows what is different.
                  onFailed={check}
                />
              ) : (
                <p className="text-sm text-slate-600">
                  {problems > 0
                    ? partial
                      ? 'No row can be saved. Correct the file and check it again.'
                      : 'Correct every row with a problem, then check the file again. Nothing is saved until all rows are right.'
                    : 'The file changes nothing.'}
                </p>
              )}
              {problems > 0 && (
                <Button
                  variant="secondary"
                  loading={busy === 'problems'}
                  disabled={busy !== ''}
                  onClick={() => download('problems', () => getImportProblems(path, file), `${name}-problems.csv`)}
                >
                  {busy !== 'problems' && <Download className="size-4" aria-hidden="true" />}
                  Rows with problems
                </Button>
              )}
              <div className="ml-auto">
                <SelectFilter
                  label="Filter by check"
                  allLabel="All rows"
                  options={Object.entries(STATUSES).map(([key, [label]]) => [key, label])}
                  value={filter}
                  onChange={setFilter}
                />
              </div>
            </div>
          </div>
          {rows.length > 0 ? (
            <DataTable label="Preview of the file" columns={previewColumns} rows={rows} />
          ) : (
            <EmptyState icon={SearchX} title="No matching rows" description="Choose another filter." />
          )}
        </section>
      )}
    </div>
  )
}
