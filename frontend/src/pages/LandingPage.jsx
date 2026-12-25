import { Link } from 'react-router'
import { ArrowRight, Building2, ClipboardList, UserRound } from 'lucide-react'
import Badge from '../components/Badge'
import Logo from '../components/Logo'
import { buttonClass } from '../components/buttonStyles'
import { useAuth } from '../hooks/useAuth'
import { homePathFor } from '../utils/roles'

const WORKFLOWS = [
  {
    icon: UserRound,
    title: 'Students',
    summary: 'Keep the academic details used in recruitment in one place.',
    steps: [
      ['Register and sign in', true],
      ['Create and update an academic profile', true],
      ['Browse jobs and check eligibility', true],
      ['Apply and track applications', true],
      ['See interview times and join online', true],
    ],
  },
  {
    icon: Building2,
    title: 'Companies',
    summary: 'Run campus hiring through the placement office.',
    steps: [
      ['Sign in with an account issued by the college', true],
      ['Request a slot for a placement drive', true],
      ['Post roles with eligibility criteria', true],
      ['Review, shortlist and select applicants', true],
      ['Schedule interviews and record feedback', true],
    ],
  },
  {
    icon: ClipboardList,
    title: 'Placement office',
    summary: 'See who is ready for recruitment and coordinate drives.',
    steps: [
      ['Review and verify student profiles', true],
      ['Manage companies and view job postings', true],
      ['Track applications and results', true],
      ['Plan the drive calendar and approve company visits', true],
      ['Monitor interviews across companies', true],
    ],
  },
]

export default function LandingPage() {
  const { isAuthenticated, role } = useAuth()

  return (
    <div className="flex min-h-dvh flex-col bg-white">
      <header className="border-b border-slate-200">
        <div className="mx-auto flex h-16 max-w-6xl items-center justify-between gap-4 px-4 sm:px-6">
          <Logo />
          <nav aria-label="Main" className="flex items-center gap-2">
            <a
              href="#workflows"
              className="mr-2 hidden rounded-md px-2 py-1 text-sm font-medium text-slate-600 hover:text-slate-900 md:block"
            >
              How it works
            </a>
            {isAuthenticated ? (
              <Link to={homePathFor(role)} className={buttonClass()}>
                Go to dashboard
              </Link>
            ) : (
              <>
                <Link to="/login" className={buttonClass('secondary')}>
                  Log in
                </Link>
                <Link to="/register" className={buttonClass('primary', 'hidden sm:inline-flex')}>
                  Register
                </Link>
              </>
            )}
          </nav>
        </div>
      </header>

      <main className="flex-1">
        <section className="bg-navy-900 text-white">
          <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 sm:py-20">
            <h1 className="max-w-2xl text-3xl leading-tight font-semibold sm:text-4xl">
              Campus Placement Management System
            </h1>
            <p className="mt-4 max-w-xl text-base leading-relaxed text-navy-100">
              One portal for students, recruiting companies and the training and placement office, from student
              profiles through to final selection.
            </p>
            {!isAuthenticated && (
              <div className="mt-8 flex flex-wrap gap-3">
                <Link
                  to="/register"
                  className="inline-flex items-center gap-2 rounded-md bg-white px-4 py-2 text-sm font-medium text-navy-900 hover:bg-navy-50 focus-visible:outline-white"
                >
                  Register as a student
                  <ArrowRight className="size-4" aria-hidden="true" />
                </Link>
                <Link
                  to="/login"
                  className="inline-flex items-center rounded-md border border-white/30 px-4 py-2 text-sm font-medium text-white hover:bg-white/10 focus-visible:outline-white"
                >
                  Log in
                </Link>
              </div>
            )}
          </div>
        </section>

        <section id="workflows" className="mx-auto max-w-6xl px-4 py-14 sm:px-6">
          <h2 className="text-xl font-semibold text-slate-900">What each role does</h2>
          <p className="mt-2 max-w-2xl text-sm text-slate-600">
            The portal is being built in phases. Steps marked as planned are not available yet.
          </p>
          <div className="mt-8 grid gap-5 md:grid-cols-3">
            {WORKFLOWS.map(({ icon: Icon, title, summary, steps }) => (
              <article key={title} className="rounded-lg border border-slate-200 p-5 shadow-xs">
                <Icon className="size-5 text-navy-700" aria-hidden="true" />
                <h3 className="mt-3 text-base font-semibold text-slate-900">{title}</h3>
                <p className="mt-1 text-sm text-slate-600">{summary}</p>
                <ol className="mt-4 divide-y divide-slate-100 border-t border-slate-100">
                  {steps.map(([label, available]) => (
                    <li key={label} className="flex items-center justify-between gap-3 py-3 text-sm text-slate-700">
                      {label}
                      <Badge tone={available ? 'success' : 'neutral'}>{available ? 'Available' : 'Planned'}</Badge>
                    </li>
                  ))}
                </ol>
              </article>
            ))}
          </div>
          <p className="mt-6 text-sm text-slate-600">
            Public registration is for students only. Company and placement office accounts are issued by the college.
          </p>
        </section>
      </main>

      <footer className="border-t border-slate-200">
        <p className="mx-auto max-w-6xl px-4 py-6 text-sm text-slate-500 sm:px-6">
          Campus Placement Management System
        </p>
      </footer>
    </div>
  )
}
