/** Skills as small labels. They are self-declared, and the surrounding card must say so. */
export default function SkillList({ skills }) {
  if (skills.length === 0) return <p className="text-sm text-slate-500">Not provided</p>
  return (
    <ul className="flex flex-wrap gap-2">
      {skills.map((skill) => (
        <li key={skill} className="rounded-md bg-slate-100 px-2.5 py-1 text-sm break-all text-slate-800">
          {skill}
        </li>
      ))}
    </ul>
  )
}
