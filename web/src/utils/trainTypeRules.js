const legacyTrainTypeLabels = {
  highSpeed: '高速动车',
  ordinary: '普速列车',
}

const speedTrainTypeLabels = {
  highSpeed: '200 km/h以上',
  ordinary: '200 km/h以下',
}

const usesSpeedCategories = date => date >= '2026-12-28'

export function trainTypeLabels(date) {
  return usesSpeedCategories(date) ? speedTrainTypeLabels : legacyTrainTypeLabels
}

export function isOrdinaryTrain(trainNo, date) {
  const normalized = String(trainNo || '').trim().toUpperCase()
  if (usesSpeedCategories(date)) return /^[DCSZNVY]\d+$/.test(normalized)
  if (/^[ZNVY]\d+$/.test(normalized)) return true

  const dTrain = normalized.match(/^D(\d+)$/)
  if (dTrain) {
    const number = Number(dTrain[1])
    return (number >= 1 && number <= 300) || (number >= 701 && number <= 800)
  }

  const cTrain = normalized.match(/^C(\d+)$/)
  if (cTrain) {
    const number = Number(cTrain[1])
    return (number >= 1 && number <= 999) || (number >= 4001 && number <= 4699)
  }

  const sTrain = normalized.match(/^S(\d+)$/)
  if (sTrain) {
    const number = Number(sTrain[1])
    return (number >= 101 && number <= 999) || (number >= 1001 && number <= 2999)
  }

  return false
}
