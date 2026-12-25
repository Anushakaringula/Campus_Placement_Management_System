import { ExternalLink } from 'lucide-react'

export default function ResumeLink({ url }) {
  if (!url) return null
  return (
    <a
      href={url}
      target="_blank"
      rel="noopener noreferrer"
      className="inline-flex items-center gap-1 font-medium text-navy-700 underline-offset-4 hover:underline"
    >
      Open resume
      <ExternalLink className="size-3.5" aria-hidden="true" />
    </a>
  )
}
