import { seatKeyForCode } from './leftTicketSeats.js'
import { isKnownSeat } from '../../utils/seatAvailability.js'

export function actualFaresBySeat(details, seats) {
  const fares = new Map()
  for (const { key, price } of details) {
    if (!isKnownSeat(seats[key]) || price <= 0) continue
    if (!fares.has(key)) fares.set(key, new Set())
    fares.get(key).add(price)
  }
  return Object.fromEntries([...fares].map(([key, prices]) => [
    key, [...prices].sort((a, b) => a - b),
  ]))
}

export function actualBerthFaresBySeat(fields, seats) {
  // 12306 的 bed_level_info 每 7 位一组：席别、铺位、以角计价的 5 位金额。
  const detail = fields[53] || ''
  if (detail.length % 7 !== 0 || !/^(?:[A-Z0-9]\d{6})+$/.test(detail)) return {}

  const fares = {}
  for (let offset = 0; offset < detail.length; offset += 7) {
    const part = detail.slice(offset, offset + 7)
    const [code, position] = part
    const allowedPositions = '3J'.includes(code) ? '123' : '456AFHI'.includes(code) ? '13' : ''
    if (!allowedPositions.includes(position)) continue
    const key = seatKeyForCode(code)
    const price = Number(part.slice(2)) / 10
    if (!isKnownSeat(seats[key]) || price <= 0) continue

    const level = Number(position)
    const berths = fares[key] ??= []
    if (!berths.some(berth => berth.level === level && berth.price === price)) {
      berths.push({ level, price })
    }
  }
  for (const berths of Object.values(fares)) {
    berths.sort((a, b) => b.level - a.level || a.price - b.price)
  }
  return fares
}
