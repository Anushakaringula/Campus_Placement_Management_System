import { useEffect, useRef } from 'react'
import { BarController, BarElement, CategoryScale, Chart, Legend, LinearScale, Tooltip } from 'chart.js'
import { CHART_COLORS } from '../utils/analytics'

// Only the parts in use, so the rest of the library is not downloaded.
Chart.register(BarController, BarElement, CategoryScale, LinearScale, Tooltip, Legend)
Chart.defaults.font.family = "'Inter Variable', sans-serif"

const INK = '#475569'
const GRID = '#e2e8f0'

/**
 * series: [{ label, values }]. Every chart stands next to a table or list with the same numbers, because a
 * screen reader cannot read a drawing. `unit` is added to the values, such as "%".
 */
export default function BarChart({ label, categories, series, horizontal = false, unit = '', maximum }) {
  const ref = useRef(null)
  // Text, so the chart is drawn again only when a number really changed.
  const data = JSON.stringify({ categories, series })

  useEffect(() => {
    const parsed = JSON.parse(data)
    const values = { beginAtZero: true, max: maximum, grid: { color: GRID }, border: { display: false } }
    values.ticks = { color: INK, precision: 0, callback: (value) => `${value}${unit}` }
    const names = { grid: { display: false }, border: { color: GRID }, ticks: { color: INK } }

    const chart = new Chart(ref.current, {
      type: 'bar',
      data: {
        labels: parsed.categories,
        datasets: parsed.series.map((one, i) => ({
          label: one.label,
          data: one.values,
          backgroundColor: CHART_COLORS[i],
          borderRadius: 4,
          maxBarThickness: 24,
          categoryPercentage: 0.7,
          barPercentage: 0.9,
        })),
      },
      options: {
        indexAxis: horizontal ? 'y' : 'x',
        animation: false,
        maintainAspectRatio: false,
        // Pointing anywhere in the row or column is enough.
        interaction: { mode: 'index', axis: horizontal ? 'y' : 'x', intersect: false },
        scales: horizontal ? { x: values, y: names } : { x: names, y: values },
        plugins: {
          legend: { display: parsed.series.length > 1, align: 'start', labels: { color: INK, boxWidth: 12, boxHeight: 12 } },
          tooltip: {
            callbacks: { label: ({ dataset, raw }) => ` ${dataset.label}: ${raw == null ? 'no data' : `${raw}${unit}`}` },
          },
        },
      },
    })
    return () => chart.destroy()
  }, [data, horizontal, unit, maximum])

  const height = horizontal ? Math.max(160, categories.length * 40 + 40) : 260

  return (
    <div className="relative" style={{ height }}>
      <canvas ref={ref} role="img" aria-label={label} />
    </div>
  )
}
