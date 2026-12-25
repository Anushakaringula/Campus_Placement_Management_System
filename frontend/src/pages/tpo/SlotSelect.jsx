import { getSlots } from '../../api/slots'
import SelectField from '../../components/SelectField'
import { useFetch } from '../../hooks/useFetch'
import { formatPeriod } from '../../utils/format'

/** Lists the slots a drive can take now. A new `key` loads them again. */
export default function SlotSelect(props) {
  const { status, data } = useFetch(getSlots)
  const slots = (data ?? []).filter((slot) => slot.status === 'AVAILABLE' && !slot.started)

  let hint = 'The drive takes its date and time from the slot'
  if (status === 'loading') hint = 'Loading available slots'
  else if (status === 'error') hint = 'Slots could not be loaded. Reload the page to choose one.'
  else if (slots.length === 0) hint = 'No available slots. Create one in the drive calendar first.'

  return (
    <SelectField
      label="Slot"
      placeholder="Choose a slot"
      options={slots.map((slot) => [slot.id, formatPeriod(slot)])}
      hint={hint}
      {...props}
    />
  )
}
