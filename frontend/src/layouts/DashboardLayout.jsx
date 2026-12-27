import { useCallback, useState } from 'react'
import { Outlet, useLocation } from 'react-router'
import { Menu } from 'lucide-react'
import AccountMenu from './AccountMenu'
import NotificationBell from './NotificationBell'
import Sidebar from './Sidebar'

export default function DashboardLayout() {
  const [menuOpen, setMenuOpen] = useState(false)
  const { pathname } = useLocation()
  const [reloads, setReloads] = useState(0)
  const closeMenu = useCallback(() => setMenuOpen(false), [])

  return (
    <div className="min-h-dvh">
      <Sidebar open={menuOpen} onClose={closeMenu} />

      <div className="lg:pl-60">
        <header className="sticky top-0 z-10 flex h-16 items-center gap-2 border-b border-slate-200 bg-white px-4 sm:px-6">
          <button
            type="button"
            onClick={() => setMenuOpen(true)}
            aria-label="Open menu"
            className="rounded-md p-2 text-slate-600 hover:bg-slate-100 lg:hidden"
          >
            <Menu className="size-5" aria-hidden="true" />
          </button>

          {/* If the notification is about the page that is already open, load that page again. */}
          <NotificationBell onOpen={({ link }) => link === pathname && setReloads((n) => n + 1)} />

          <AccountMenu />
        </header>

        <main key={reloads} className="mx-auto max-w-6xl px-4 py-6 sm:px-6 lg:py-8">
          <Outlet />
        </main>
      </div>
    </div>
  )
}
