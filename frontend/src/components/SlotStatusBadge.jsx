import { SLOT_STATUSES, displaySlotStatus } from '../utils/slots'
import Badge from './Badge'

export default function SlotStatusBadge({ slot }) {
  const { label, tone } = SLOT_STATUSES[displaySlotStatus(slot)]
  return <Badge tone={tone}>{label}</Badge>
}
