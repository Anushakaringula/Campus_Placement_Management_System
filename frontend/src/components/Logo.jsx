import { Link } from 'react-router'
import { GraduationCap } from 'lucide-react'

export default function Logo({ to = '/', inverted = false }) {
  return (
    <Link to={to} className="flex shrink-0 items-center gap-2.5">
      <span
        className={`flex size-9 shrink-0 items-center justify-center rounded-md ${
          inverted ? 'bg-white/10 text-white' : 'bg-navy-800 text-white'
        }`}
      >
        <GraduationCap className="size-5" aria-hidden="true" />
      </span>
      <span className={`text-sm leading-tight font-semibold ${inverted ? 'text-white' : 'text-navy-900'}`}>
        Campus Placement
        <span className={`block text-xs font-normal ${inverted ? 'text-navy-200' : 'text-slate-500'}`}>
          Management System
        </span>
      </span>
    </Link>
  )
}
