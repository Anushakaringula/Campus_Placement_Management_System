import { useEffect, useRef } from 'react'
import { NavLink } from 'react-router'
import { X } from 'lucide-react'
import Logo from '../components/Logo'
import { useAuth } from '../hooks/useAuth'
import { ROLE_LABELS, homePathFor } from '../utils/roles'
import { NAVIGATION } from './navigation'

function SidebarContent({ onNavigate, closeButton }) {
  const { role } = useAuth()

  return (
    <div className="flex h-full flex-col bg-navy-900">
      <div className="flex h-16 items-center justify-between border-b border-white/10 px-5">
        <Logo to={homePathFor(role)} inverted />
        {closeButton}
      </div>
      <nav aria-label="Main" className="flex-1 space-y-1 px-3 py-4">
        {(NAVIGATION[role] ?? []).map(({ to, label, icon: Icon }) => (
          <NavLink
            key={to}
            to={to}
            onClick={onNavigate}
            className={({ isActive }) =>
              `flex items-center gap-3 rounded-md px-3 py-2 text-sm font-medium transition-colors focus-visible:outline-white ${
                isActive ? 'bg-white/10 text-white' : 'text-navy-200 hover:bg-white/5 hover:text-white'
              }`
            }
          >
            <Icon className="size-4" aria-hidden="true" />
            {label}
          </NavLink>
        ))}
      </nav>
      <p className="border-t border-white/10 px-5 py-4 text-xs text-navy-200">{ROLE_LABELS[role]} portal</p>
    </div>
  )
}

export default function Sidebar({ open, onClose }) {
  const dialogRef = useRef(null)

  // A native dialog gives the mobile menu focus trapping and Escape-to-close.
  useEffect(() => {
    const dialog = dialogRef.current
    if (open && !dialog.open) dialog.showModal()
    if (!open && dialog.open) dialog.close()
  }, [open])

  return (
    <>
      <aside className="fixed inset-y-0 left-0 hidden w-60 lg:block">
        <SidebarContent />
      </aside>

      <dialog
        ref={dialogRef}
        aria-label="Navigation menu"
        onClose={onClose}
        onClick={(event) => event.target === dialogRef.current && onClose()}
        className="m-0 h-dvh max-h-none w-72 max-w-[85vw] backdrop:bg-slate-900/50 lg:hidden"
      >
        <SidebarContent
          onNavigate={onClose}
          closeButton={
            <button
              type="button"
              onClick={onClose}
              aria-label="Close menu"
              className="rounded-md p-1.5 text-navy-200 hover:text-white focus-visible:outline-white"
            >
              <X className="size-5" aria-hidden="true" />
            </button>
          }
        />
      </dialog>
    </>
  )
}
