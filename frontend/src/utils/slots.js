export const SLOT_STATUSES = {
  AVAILABLE: { label: 'Available', tone: 'success' },
  RESERVED: { label: 'Reserved', tone: 'warning' },
  BOOKED: { label: 'Booked', tone: 'info' },
  BLOCKED: { label: 'Blocked', tone: 'danger' },
  PAST: { label: 'Past, not used', tone: 'neutral' },
}

/** An available slot that has started can no longer be booked, so "Available" would be misleading. */
export const displaySlotStatus = (slot) => (slot.status === 'AVAILABLE' && slot.started ? 'PAST' : slot.status)

export const SLOT_PRESETS = [
  ['Full day', '09:00', '17:00'],
  ['Morning', '09:00', '13:00'],
  ['Afternoon', '13:00', '17:00'],
]

/** Today as YYYY-MM-DD in India, whatever the browser's time zone. */
export const todayInIndia = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Kolkata' }).format(new Date())

export const slotStats = (counts) => [
  ['Available', counts.available],
  ['Pending requests', counts.pending],
  ['Booked', counts.booked],
  ['Blocked', counts.blocked],
]
