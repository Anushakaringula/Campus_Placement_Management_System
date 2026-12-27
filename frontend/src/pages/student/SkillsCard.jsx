import { useState } from 'react'
import toast from 'react-hot-toast'
import { updateMySkills } from '../../api/students'
import Button from '../../components/Button'
import Card from '../../components/Card'
import FormAlert from '../../components/FormAlert'
import SkillList from '../../components/SkillList'
import SkillsInput from '../../components/SkillsInput'
import { useForm } from '../../hooks/useForm'

function SkillsForm({ skills, onSaved, onCancel }) {
  const { field, formError, submitting, handleSubmit } = useForm({
    initialValues: { skills },
    validate: () => ({}),
    onSubmit: async (form) => {
      const profile = await updateMySkills(form.skills)
      toast.success('Skills updated')
      onSaved(profile)
    },
  })

  return (
    <form onSubmit={handleSubmit} noValidate className="space-y-4">
      <FormAlert message={formError} />
      <SkillsInput label="Skills" hint="Press Enter or Add after each skill. Up to 30." {...field('skills')} />
      <div className="flex justify-end gap-3">
        <Button variant="secondary" onClick={onCancel} disabled={submitting}>
          Cancel
        </Button>
        <Button type="submit" loading={submitting}>
          Save skills
        </Button>
      </div>
    </form>
  )
}

/** Separate from the profile form, because skills can always change and are never reviewed. */
export default function SkillsCard({ profile, onSaved }) {
  const [editing, setEditing] = useState(false)

  return (
    <Card
      title="Skills"
      description="Declared by you. The placement office does not verify them, and you can change them at any time without a new review."
      className="mt-5 max-w-4xl"
      action={
        !editing && (
          <Button variant="secondary" className="shrink-0" onClick={() => setEditing(true)}>
            Edit skills
          </Button>
        )
      }
    >
      {editing ? (
        <SkillsForm
          skills={profile.skills}
          onCancel={() => setEditing(false)}
          onSaved={(saved) => {
            setEditing(false)
            onSaved(saved)
          }}
        />
      ) : (
        <SkillList skills={profile.skills} />
      )}
    </Card>
  )
}
