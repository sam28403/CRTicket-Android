import { showNonRunningTrains } from '../timetableVisibility.js'
import { requireNetwork } from '../networkFeatures.js'
import { nativeFetch } from './nativeFetch.js'
import { queryLcrTrainInfo, queryTrainInfo, validateTrainQuery } from './trainInfo.js'
import { fallbackDatabase } from './timetables/supplements.js'
import { loadLltDatabase } from './lltLoader.js'
import { listLltTrains, validListDate } from './lltList.js'
import { lltTrainDetail } from './lltDetail.js'
import { queryLeftTicket } from './leftTicket.js'
import { requestStation } from './station.js'
import { waitForRequest } from '../../utils/requests.js'
import { createLcrTimetableLoader } from './lcrTimetable.js'
import { combineTrainResults, lcrTrainDetail, listLcrTrains } from './timetables/lcrOffline.js'
import { hasLcrOperatingRule } from './lcrOperatingDays.js'
import { listStationSummaries, summarizeStation } from './stationDiscovery.js'
import { isVientianeStation } from '../../utils/stationTimeZone.js'
import {
    findInternationalDomesticRecord, internationalDomesticRecords, internationalQueryCode, internationalTrainDetail,
} from './internationalTrain.js'

const summaries = new WeakMap()
const loadLcrTimetable = createLcrTimetableLoader(nativeFetch)

export function resolveOfflineTrainDetail(database, train, date, {
    imported = false, includeNotRunning = false, exactOnly = false,
} = {}) {
    if (imported) return lltTrainDetail(database, train, date, includeNotRunning, exactOnly)
    const code = internationalQueryCode(train)
    const international = internationalTrainDetail(code, date)
    const lcr = lcrTrainDetail(train, date)
    const exactRecord = exactOnly || internationalDomesticRecords(code).includes(train)
    const scheduled = international && !exactRecord
        ? findInternationalDomesticRecord(database, code, date)
        : null
    const domestic = lltTrainDetail(
        database, exactRecord ? train : scheduled?.train ?? code, date, includeNotRunning, exactRecord,
    )
    if (international) {
        return domestic.stops.length
            ? combineTrainResults([domestic, international])
            : { success: true, ...international }
    }
    if (!domestic.stops.length && (lcr.stops.length || hasLcrOperatingRule(train))) return lcr
    if (!lcr.stops.length) return domestic
    return combineTrainResults([domestic, lcr])
}

export async function requestRailway(path, signal) {
    const url = new URL(path, 'https://phone.invalid')
    const query = Object.fromEntries(url.searchParams)
    if (url.pathname === '/station') return requestStation(query, signal)
    if (url.pathname === '/left-ticket') {
        requireNetwork()
        return queryLeftTicket(query, nativeFetch, signal)
    }
    if (url.pathname === '/train-info') {
        requireNetwork()
        const train = internationalQueryCode(query.train?.trim().toUpperCase())
        const error = validateTrainQuery({ train, date: query.date })
        if (error) throw new Error(error)
        if (query.dataset === 'lcr') {
            return { success: true, ...await waitForRequest(queryLcrTrainInfo(train, query.date, loadLcrTimetable), signal) }
        }
        if (query.dataset) throw new Error('请选择有效时刻表')
        const fetchImpl = (upstream, options) => nativeFetch(upstream, {
            ...options,
            signal: signal && options.signal ? AbortSignal.any([signal, options.signal]) : signal || options.signal,
        })
        return { success: true, ...await waitForRequest(queryTrainInfo(train, query.date, fetchImpl, loadLltDatabase, loadLcrTimetable), signal) }
    }
    if (!validListDate(query.date)) throw new Error('请选择有效日期')
    const isDetail = url.pathname === '/llt-trains/detail'
    if (isDetail && query.dataset && query.dataset !== 'lcr') throw new Error('请选择有效时刻表')
    if (isDetail && query.dataset === 'lcr') return lcrTrainDetail(query.train, query.date)
    let loadError
    let database
    try {
        database = url.pathname === '/llt-trains' && query.refresh === '1'
            ? await loadLltDatabase.refresh()
            : await loadLltDatabase()
    } catch (error) {
        database = fallbackDatabase(error, loadLltDatabase)
        loadError = error
    }
    const discovery = query.discovery === '1'
        ? { archiveKey: loadLltDatabase.archiveKey }
        : {}
    if (url.pathname === '/station/discovery') {
        if (query.vientianeDate !== undefined && !validListDate(query.vientianeDate)) {
            throw new Error('请选择有效日期')
        }
        const includeLcr = !loadLltDatabase.usingImported
        let stations = listStationSummaries(database, query.date, {
            includeLcr, vientianeDate: query.vientianeDate,
        })
        // 北京零点至一点间预取万象跨日统计，换日时不再请求整张站表。
        if (query.discovery === '1' && query.vientianeDate < query.date) {
            stations = stations.map(row => isVientianeStation(row.station) ? {
                ...row,
                nextDay: {
                    date: query.date,
                    ...summarizeStation(database, row.station, query.date, includeLcr),
                },
            } : row)
        }
        return { success: true, date: query.date, ...discovery, stations }
    }
    const includeNotRunning = (isDetail || query.discovery !== '1') && showNonRunningTrains()
    if (isDetail) {
        const detail = resolveOfflineTrainDetail(database, query.train, query.date, {
            imported: loadLltDatabase.usingImported, includeNotRunning, exactOnly: query.exact === 'true',
        })
        if (loadError && !detail.stops.length && !detail.dataset && !database.trains.has(query.train)) {
            throw loadError
        }
        return detail
    }
    if (url.pathname !== '/llt-trains') throw new Error('未知的铁路接口')
    let cache = summaries.get(database)
    if (!cache) summaries.set(database, cache = new Map())
    const key = `${query.date}:${includeNotRunning}`
    if (!cache.has(key)) {
        if (cache.size >= 8) cache.delete(cache.keys().next().value)
        const list = listLltTrains(database, query.date, includeNotRunning)
        cache.set(key, loadLltDatabase.usingImported ? list : listLcrTrains(query.date, list))
    }
    const list = cache.get(key)
    if (loadError && !list.total) throw loadError
    return { success: true, ...list, ...discovery }
}
