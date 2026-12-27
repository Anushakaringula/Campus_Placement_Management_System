export const MAX_SKILLS = 30

// Suggestions only, so that students and companies tend to use the same names. Any skill is accepted.
export const SKILL_SUGGESTIONS = [
  'AutoCAD',
  'AWS',
  'C',
  'C++',
  'CSS',
  'Data Structures',
  'Docker',
  'Embedded C',
  'Excel',
  'Git',
  'HTML',
  'Java',
  'JavaScript',
  'Kubernetes',
  'Linux',
  'Machine Learning',
  'MATLAB',
  'MongoDB',
  'MySQL',
  'Node.js',
  'PostgreSQL',
  'Python',
  'React',
  'SolidWorks',
  'Spring Boot',
  'SQL',
  'TypeScript',
  'Verilog',
  'VLSI',
]

const sameSkill = (a, b) => a.toLowerCase() === b.toLowerCase()

/** Adds the comma-separated skills in `text`. Capital letters and extra spaces do not make a skill different. */
export function addSkills(skills, text) {
  const added = text
    .split(',')
    .map((skill) => skill.trim().replace(/\s+/g, ' '))
    .filter(Boolean)
    // Uses the suggested spelling, so "java" becomes "Java".
    .map((skill) => SKILL_SUGGESTIONS.find((known) => sameSkill(known, skill)) ?? skill)

  return added
    .reduce((all, skill) => (all.some((other) => sameSkill(other, skill)) ? all : [...all, skill]), skills)
    .slice(0, MAX_SKILLS)
}
