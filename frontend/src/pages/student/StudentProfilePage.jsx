import { useState } from 'react'
import toast from 'react-hot-toast'
import { Pencil } from 'lucide-react'
import { createMyProfile, getMyProfile, updateMyProfile } from '../../api/students'
import Button from '../../components/Button'
import Card from '../../components/Card'
import DetailList from '../../components/DetailList'
import ErrorState from '../../components/ErrorState'
import PageHeader from '../../components/PageHeader'
import PageLoader from '../../components/PageLoader'
import { useAuth } from '../../hooks/useAuth'
import { useFetch } from '../../hooks/useFetch'
import { getErrorMessage } from '../../utils/errors'
import { academicItems } from '../../utils/profile'
import ProfileForm from './ProfileForm'
import SkillsCard from './SkillsCard'
import VerificationNotice from './VerificationNotice'

export default function StudentProfilePage() {
  const { user } = useAuth()
  const { status, data: profile, error, reload, setData } = useFetch(getMyProfile)
  const [editing, setEditing] = useState(false)

  const save = async (form) => {
    try {
      const saved = profile ? await updateMyProfile(form) : await createMyProfile(form)
      setData(saved)
      setEditing(false)
      if (!profile) toast.success('Profile created')
      // True for a returned profile, and for a verified one with new details.
      else
        toast.success(
          profile.verificationStatus !== 'PENDING' && saved.verificationStatus === 'PENDING'
            ? 'Profile sent for review'
            : 'Profile updated',
        )
    } catch (failure) {
      // The TPO may have verified the profile while this form was open.
      if (failure.response?.status === 409) getMyProfile().then(setData, () => {})
      // An expired session already shows its own message.
      if (failure.response?.status !== 401) toast.error('Profile was not saved')
      throw failure
    }
  }

  if (status === 'loading') return <PageLoader label="Loading your profile" />
  if (status === 'error') return <ErrorState message={getErrorMessage(error)} onRetry={reload} />

  const showForm = !profile || editing

  return (
    <>
      <PageHeader
        title="My profile"
        description={
          profile ? 'These details are visible to the placement office.' : 'Add your academic details to create your profile.'
        }
        action={
          !showForm && (
            <Button onClick={() => setEditing(true)}>
              <Pencil className="size-4" aria-hidden="true" />
              Edit profile
            </Button>
          )
        }
      />
      {profile && (
        <Card title="Verification" className="mb-5 max-w-4xl">
          <VerificationNotice profile={profile} />
        </Card>
      )}
      <Card title={profile ? 'Academic and contact details' : 'Create profile'} className="max-w-4xl">
        {showForm ? (
          <ProfileForm
            profile={profile}
            name={profile?.name ?? user.name}
            email={profile?.email ?? user.email}
            onSave={save}
            onCancel={profile ? () => setEditing(false) : undefined}
          />
        ) : (
          <DetailList
            items={[
              ['Name', profile.name],
              ['Email', profile.email],
              ['Roll number', profile.rollNumber],
              ...academicItems(profile),
              ['Phone number', profile.phoneNumber],
            ]}
          />
        )}
      </Card>
      {profile && <SkillsCard profile={profile} onSaved={setData} />}
    </>
  )
}
