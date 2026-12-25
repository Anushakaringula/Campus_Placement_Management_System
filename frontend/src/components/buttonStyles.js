const BASE =
  'inline-flex items-center justify-center gap-2 rounded-md px-4 py-2 text-sm font-medium transition-colors disabled:cursor-not-allowed disabled:opacity-60'

const VARIANTS = {
  primary: 'bg-navy-800 text-white hover:bg-navy-900',
  secondary: 'border border-slate-300 bg-white text-slate-700 hover:bg-slate-50',
}

/** Shared by <Button> and by links that should look like buttons. */
export const buttonClass = (variant = 'primary', extra = '') => `${BASE} ${VARIANTS[variant]} ${extra}`
