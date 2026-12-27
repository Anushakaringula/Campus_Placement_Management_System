import { ChevronDown, LogOut } from 'lucide-react'
import { Link } from 'react-router'
import { useAuth } from '../hooks/useAuth'
import { usePopover } from '../hooks/usePopover'
import { ROLES, ROLE_LABELS } from '../utils/roles'

const PROFILES = {
  [ROLES.STUDENT]: ['/student/profile', 'My profile'],
  [ROLES.COMPANY]: ['/company/profile', 'Company profile'],
}

const ENTRY = 'flex w-full items-center gap-2 px-4 py-2.5 text-left text-sm text-slate-700 hover:bg-slate-50'

const initialsOf = (name) =>
  name
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((part) => part[0].toUpperCase())
    .join('')

export default function AccountMenu() {
  const { user, logout } = useAuth()
  const { open, containerRef, buttonRef, close, toggle } = usePopover()
  const profile = PROFILES[user.role]

  return (
    <div ref={containerRef} className="relative min-w-0">
      <button
        ref={buttonRef}
        type="button"
        onClick={toggle}
        aria-expanded={open}
        aria-controls={open ? 'account-menu' : undefined}
        className="flex max-w-full items-center gap-3 rounded-md p-1.5 text-left hover:bg-slate-100"
      >
        <span
          aria-hidden="true"
          className="flex size-9 shrink-0 items-center justify-center rounded-full bg-navy-100 text-xs font-semibold text-navy-800"
        >
          {initialsOf(user.name)}
        </span>
        <span className="sr-only">Account: </span>
        <span className="hidden min-w-0 leading-tight sm:block">
          <span className="block truncate text-sm font-medium text-slate-900">{user.name}</span>
          <span className="block truncate text-xs text-slate-500">{ROLE_LABELS[user.role]}</span>
        </span>
        <ChevronDown className="size-4 shrink-0 text-slate-500" aria-hidden="true" />
      </button>
      {open && (
        <div
          id="account-menu"
          className="absolute top-full right-0 z-20 mt-2 w-64 rounded-lg border border-slate-200 bg-white py-1 shadow-lg"
        >
          <div className="border-b border-slate-200 px-4 py-3">
            <p className="text-sm font-medium break-words text-slate-900">{user.name}</p>
            <p className="mt-0.5 text-xs break-words text-slate-500">{user.email}</p>
          </div>
          {profile && (
            <Link to={profile[0]} onClick={close} className={ENTRY}>
              {profile[1]}
            </Link>
          )}
          <button type="button" onClick={logout} className={ENTRY}>
            <LogOut className="size-4 text-slate-500" aria-hidden="true" />
            Log out
          </button>
        </div>
      )}
    </div>
  )
}
