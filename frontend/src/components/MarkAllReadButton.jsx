import { useState } from 'react'
import toast from 'react-hot-toast'
import { useNotifications } from '../hooks/useNotifications'
import { getErrorMessage } from '../utils/errors'
import Button from './Button'

export default function MarkAllReadButton({ newestSeen, className }) {
  const { unread, markAllRead } = useNotifications()
  const [saving, setSaving] = useState(false)

  const save = async () => {
    setSaving(true)
    try {
      await markAllRead(newestSeen)
    } catch (error) {
      toast.error(getErrorMessage(error))
    } finally {
      setSaving(false)
    }
  }

  return (
    <Button variant="secondary" loading={saving} disabled={unread === 0} onClick={save} className={className}>
      Mark all as read
    </Button>
  )
}
