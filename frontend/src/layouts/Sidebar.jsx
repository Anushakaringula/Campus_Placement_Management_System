import { useEffect, useId, useRef } from 'react'
import { NavLink } from 'react-router'
import { X } from 'lucide-react'
import Logo from '../components/Logo'
import { useAuth } from '../hooks/useAuth'
import { homePathFor } from '../utils/roles'
import { NAVIGATION } from './navigation'

function SidebarContent({ onNavigate, closeButton }) {
  const { role } = useAuth()
  const id = useId()

  return (
    <div className="flex h-full flex-col bg-navy-900">
      <div className="flex h-16 shrink-0 items-center justify-between border-b border-white/10 px-5">
        <Logo to={homePathFor(role)} inverted />
        {closeButton}
      </div>
      <nav aria-label="Main" className="flex-1 space-y-3 overflow-y-auto px-3 py-3">
        {(NAVIGATION[role] ?? []).map(({ group, links }, i) => (
          <div key={group}>
            <p id={`${id}${i}`} className="px-3 pb-1 text-xs font-medium text-navy-300">
              {group}
            </p>
            <ul aria-labelledby={`${id}${i}`}>
              {links.map(({ to, label, icon: Icon }) => (
                <li key={to}>
                  <NavLink
                    to={to}
                    onClick={onNavigate}
                    className={({ isActive }) =>
                      `flex items-center gap-3 rounded-md px-3 py-2 text-sm font-medium transition-colors focus-visible:-outline-offset-2 focus-visible:outline-white lg:py-1.5 ${
                        isActive ? 'bg-white/10 text-white' : 'text-navy-200 hover:bg-white/5 hover:text-white'
                      }`
                    }
                  >
                    <Icon className="size-4 shrink-0" aria-hidden="true" />
                    {label}
                  </NavLink>
                </li>
              ))}
            </ul>
          </div>
        ))}
      </nav>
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
