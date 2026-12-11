import { computed, ref, watch } from 'vue'
import { trainStopsInTimeZone, trainTimeZoneSettings } from '../utils/trainTimeZoneDisplay.js'

export function useTrainTimeZone(timing, schedule = timing) {
  const selected = ref('')
  const settings = computed(() => trainTimeZoneSettings(schedule.value))
  const options = computed(() => settings.value?.options ?? [])
  watch(settings, value => {
    selected.value = value?.defaultZone ?? ''
  }, { flush: 'sync', immediate: true })
  const result = computed(() => {
    const snapshot = timing.value
    const zone = options.value.find(option => option.value === selected.value)
    if (!snapshot || !zone) return snapshot
    const convert = stops => trainStopsInTimeZone(stops, zone.value, snapshot.timeZone)
    return {
      ...snapshot,
      stops: convert(snapshot.stops),
      ...(snapshot.scheduledStops ? { scheduledStops: convert(snapshot.scheduledStops) } : {}),
      displayTimeZone: zone.label,
    }
  })
  return {
    result, selected, options,
    select(value) {
      if (options.value.some(zone => zone.value === value)) selected.value = value
    },
  }
}
