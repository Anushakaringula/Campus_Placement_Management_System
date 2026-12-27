import { Link } from 'react-router'
import { ArrowRight, Building2, ClipboardList, UserRound } from 'lucide-react'
import Logo from '../components/Logo'
import { buttonClass } from '../components/buttonStyles'
import { useAuth } from '../hooks/useAuth'
import { useTitle } from '../hooks/useTitle'
import { homePathFor } from '../utils/roles'

const FLOW = [
  ['Profile', 'Students enter their academic details and upload a resume. The placement office verifies them.'],
  ['Drive', 'A company requests a slot, and the placement office approves the visit. Eligible students see the jobs and apply.'],
  ['Rounds', 'The company runs tests and interviews round by round, and students see each published result.'],
  ['Offer', 'Selected students accept or decline their offers. The placement policy decides what they may apply for next.'],
]

const ROLES = [
  {
    icon: UserRound,
    title: 'Students',
    points: [
      'See for every job which requirement you meet and which you do not',
      'Follow each application from the first round to the offer',
      'Find deadlines, rounds and interviews in one calendar',
    ],
  },
  {
    icon: Building2,
    title: 'Companies',
    points: [
      'Book a campus slot and publish jobs with your own criteria',
      'Shortlist many applicants at once and import round results',
      'Schedule interviews, release offers and read your own analytics',
    ],
  },
  {
    icon: ClipboardList,
    title: 'Placement office',
    points: [
      'Verify profiles, plan drives and approve company visits',
      'Set the placement policy, such as who may apply after an offer',
      'Follow placements in analytics, reports and an audit log',
    ],
  },
]

export default function LandingPage() {
  const { isAuthenticated, role } = useAuth()
  useTitle()

  return (
    <div className="flex min-h-dvh flex-col bg-white">
      <header className="border-b border-slate-200">
        <div className="mx-auto flex h-16 max-w-6xl items-center justify-between gap-4 px-4 sm:px-6">
          <Logo />
          <nav aria-label="Main" className="flex items-center gap-2 whitespace-nowrap">
            {isAuthenticated ? (
              <Link to={homePathFor(role)} className={buttonClass()}>
                Go to dashboard
              </Link>
            ) : (
              <>
                <Link to="/login" className={buttonClass('secondary')}>
                  Log in
                </Link>
                {/* On a phone, the button below the title is enough. */}
                <span className="hidden sm:block">
                  <Link to="/register" className={buttonClass()}>
                    Register
                  </Link>
                </span>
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
              One portal for students, recruiting companies and the training and placement office, from the verified
              profile to the accepted offer.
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

        <section aria-labelledby="flow" className="mx-auto max-w-6xl px-4 py-14 sm:px-6">
          <h2 id="flow" className="text-xl font-semibold text-slate-900">
            How recruitment works
          </h2>
          <ol className="mt-8 grid gap-x-8 gap-y-8 sm:grid-cols-2 lg:grid-cols-4">
            {FLOW.map(([title, text], i) => (
              <li key={title} className="border-t-2 border-navy-800 pt-4">
                <h3 className="text-base font-semibold text-slate-900">
                  <span className="mr-2 text-navy-700 tabular-nums">{i + 1}</span>
                  {title}
                </h3>
                <p className="mt-2 text-sm leading-relaxed text-slate-600">{text}</p>
              </li>
            ))}
          </ol>
        </section>

        <section aria-labelledby="roles" className="border-t border-slate-200 bg-slate-50">
          <div className="mx-auto max-w-6xl px-4 py-14 sm:px-6">
            <h2 id="roles" className="text-xl font-semibold text-slate-900">
              What each role does
            </h2>
            <div className="mt-8 grid gap-x-10 gap-y-10 md:grid-cols-3">
              {ROLES.map(({ icon: Icon, title, points }) => (
                <div key={title}>
                  <h3 className="flex items-center gap-2 text-base font-semibold text-slate-900">
                    <Icon className="size-5 text-navy-700" aria-hidden="true" />
                    {title}
                  </h3>
                  <ul className="mt-3 list-disc space-y-2 pl-5 text-sm leading-relaxed text-slate-700 marker:text-slate-400">
                    {points.map((point) => (
                      <li key={point}>{point}</li>
                    ))}
                  </ul>
                </div>
              ))}
            </div>
            <p className="mt-10 text-sm text-slate-600">
              Public registration is for students only. Company and placement office accounts are issued by the college.
            </p>
          </div>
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
