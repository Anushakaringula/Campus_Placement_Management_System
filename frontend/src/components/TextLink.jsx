import { Link } from 'react-router'

export default function TextLink({ className = '', ...props }) {
  return <Link className={`font-medium text-navy-700 underline-offset-4 hover:underline ${className}`} {...props} />
}
