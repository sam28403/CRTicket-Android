import { findLltTrainCandidates, isNonAcTrain } from './lltList.js'

export function lltTrainDetail(database, train, date, includeNotRunning = false, exactOnly = false) {
  if (typeof train !== 'string' || train.length > 40
    || !/^[A-Z]?\d{1,5}[A-Z]?(?:\/[A-Z]?\d{1,5}[A-Z]?)*$/.test(train)) {
    throw new Error('请选择有效车次')
  }
  const running = findLltTrainCandidates(database, train, date, false, exactOnly)
  const candidates = running.length || !includeNotRunning
    ? running
    : findLltTrainCandidates(database, train, date, true, exactOnly)
  if (candidates.length < 2) return makeDetail(candidates[0], train, date, database.version)

  const [primary, ...alternatives] = candidates.map(item => ({
    ...makeDetail(item, train, date, database.version),
    record: item.train,
  }))
  return { ...primary, alternatives }
}

function makeDetail(item, train, date, version) {
  const stops = item?.stops || []
  return {
    success: true,
    train: item?.train || train,
    date,
    source: '路路通',
    ...(item && isNonAcTrain(item) ? { noAirConditioning: true } : {}),
    mileageVersion: version,
    from: stops[0]?.station || '',
    to: stops.at(-1)?.station || '',
    stops,
    warnings: [],
  }
}
