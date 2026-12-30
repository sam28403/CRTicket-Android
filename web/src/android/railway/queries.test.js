import test from 'node:test'
import assert from 'node:assert/strict'
import { queryLeftTicket, parseTrains, validateQuery } from './leftTicket.js'
import { normalizeStops, matchesTrain, queryTrainInfo, validateTrainQuery } from './trainInfo.js'
import { requiresOfflineTrainQuery } from '../../utils/trainQuerySource.js'

const date = new Date(Date.now() + 8 * 3600000).toISOString().slice(0, 10)

test('CI date setting permits out-of-range railway requests and keeps calendar validation', async () => {
    const original = globalThis.CRTicketDeveloper
    const date = '2200-07-01'
    const ticket = { from: 'BJP', to: 'SHH', date }
    const train = { train: 'G1', date }
    const datesRequested = []
    const upstream = async address => {
        const url = new URL(address)
        if (url.pathname.endsWith('/init')) return new Response("var CLeftTicketUrl = 'leftTicket/queryG'")
        datesRequested.push(url.searchParams.get('leftTicketDTO.train_date'))
        return Response.json({ status: true, data: { result: [], map: {} } })
    }
    try {
        delete globalThis.CRTicketDeveloper
        assert.notEqual(validateTrainQuery(train), '')
        await assert.rejects(queryLeftTicket(ticket, upstream), /15 天/)
        globalThis.CRTicketDeveloper = { unrestrictedDateSelection: () => true }
        assert.equal(validateTrainQuery(train), '')
        for (const date of ['2200-07-01', '1999-01-01']) {
            await queryLeftTicket({ ...ticket, date }, upstream)
        }
        assert.deepEqual(datesRequested, ['2200-07-01', '1999-01-01'])
        for (const date of ['2200-02-30', '0000-01-01']) {
            assert.notEqual(validateTrainQuery({ ...train, date }), '')
            assert.notEqual(validateQuery({ ...ticket, date }), '')
        }
    } finally {
        if (original === undefined) delete globalThis.CRTicketDeveloper
        else globalThis.CRTicketDeveloper = original
    }
})

test('S2101 enters offline mode for empty and inaccessible 12306 results', async () => {
    const database = { version: '20261024', trains: new Map([['S2101', {
        train: 'S2101', stops: [
            { station: '甲', arrival: null, departure: '08:00', mileage: 0 },
            { station: '乙', arrival: '09:00', departure: null, mileage: 50 },
        ],
    }]]) }
    const queries = [
        async () => Response.json({ data: [] }),
        async () => { throw new Error('12306 unavailable') },
    ]
    for (const fetchImpl of queries) {
        const result = await queryTrainInfo('S2101', date, fetchImpl, async () => database)
        assert.equal(result.offlineFallback, true)
        assert.equal(requiresOfflineTrainQuery(undefined, result), true)
        assert.equal(result.stops.length, 2)
    }
})

test('historical train queries use the mobile schedule only for the selected train and date', async () => {
    const original = globalThis.CRTicketDeveloper
    const date = '2026-01-10'
    const paths = []
    const fetchImpl = async (address, options) => {
        const { pathname } = new URL(address)
        paths.push(pathname)
        if (!pathname.endsWith('travelServiceQrcodeTrainInfo')) return Response.json({ data: [] })
        assert.equal(options.method, 'POST')
        assert.deepEqual(options.body, { trainCode: 'G1', startDay: '20260110' })
        return Response.json({ status: true, data: {
            startTrainDate: requestedDate, startTrainCode: 'G1',
            trainDetail: { stationTrainCodeAll: 'G1', stopTime: [
                { stationName: '北京南', stationTrainCode: 'G1', startTime: '2350' },
                { stationName: '上海虹桥', stationTrainCode: 'G1', arriveTime: '0510' },
            ] },
        } })
    }
    const loadDatabase = async () => ({ trains: new Map() })
    let requestedDate = '20260110'
    try {
        globalThis.CRTicketDeveloper = { unrestrictedDateSelection: () => true }
        const result = await queryTrainInfo('G1', date, fetchImpl, loadDatabase)
        assert.equal(paths.length, 1)
        assert.equal(result.date, date)
        assert.equal(result.stops[0].departure, '23:50')
        assert.equal(result.stops[1].arrival, '05:10')
        assert.equal(result.stops[1].arrivalDay, 1)

        requestedDate = '20260111'
        const mismatched = await queryTrainInfo('G1', date, fetchImpl, loadDatabase)
        assert.equal(mismatched.stops.length, 0)
        assert.equal(paths.at(-1), '/search/v1/train/search')
    } finally {
        if (original === undefined) delete globalThis.CRTicketDeveloper
        else globalThis.CRTicketDeveloper = original
    }
})

test('phone queries the current 12306 endpoint and preserves seat meanings', async () => {
    const fields = Array(56).fill('')
    Object.assign(fields, {
        1: '预订', 2: 'train-id', 3: 'G1', 6: 'BJP', 7: 'SHH',
        8: '08:00', 9: '12:30', 10: '04:30', 11: 'Y',
        26: '无', 30: '有', 31: '5', 32: '0',
    })
    const data = { result: [fields.join('|')], map: { BJP: '北京', SHH: '上海' } }
    const urls = []
    const result = await queryLeftTicket({ from: 'BJP', to: 'SHH', date }, async url => {
        urls.push(url)
        return url.endsWith('/init')
            ? new Response("var CLeftTicketUrl = 'leftTicket/queryG'")
            : Response.json({ status: true, data })
    })
    assert.equal(result.trains[0].seats.second, '>20')
    assert.equal(result.trains[0].seats.standing, '0')
    assert.match(urls[1], /leftTicket\/queryG/)
    assert.throws(() => parseTrains({ result: ['broken'], map: {} }))
})

test('train lookup uses exact train matches and calculates midnight crossings', async () => {
    assert.equal(matchesTrain('G10', 'G1'), false)
    assert.equal(matchesTrain('G1/2', 'G2'), true)
    const stops = normalizeStops([
        { station_name: '北京南', start_time: '23:50' },
        { station_name: '上海虹桥', arrive_time: '05:30' },
    ], 'G1')
    assert.equal(stops[1].arrivalDay, 1)
    const result = await queryTrainInfo('G1', date, async url => {
        if (url.includes('/search/')) return Response.json({ data: [{
            train_no: 'train-id', station_train_code: 'G1',
            from_station: '北京南', to_station: '上海虹桥',
        }] })
        return Response.json({ data: { data: [
            { station_name: '北京南', start_time: '08:00' },
            { station_name: '上海虹桥', arrive_time: '12:30' },
        ] } })
    }, async () => ({ version: '20261004', trains: new Map([['G1', {
        train: 'G1', stops: [
            { station: '北京南', mileage: 0 },
            { station: '上海虹桥', mileage: 1318 },
        ],
    }]]) }))
    assert.deepEqual(result.stops.map(stop => stop.mileage), [0, 1318])
})

test('在线停站唯一匹配时补入调向标记，缺失里程不阻止补全', async () => {
    const fetchImpl = async url => url.includes('/search/')
        ? Response.json({ data: [{ train_no: 'id', station_train_code: '6856/6857' }] })
        : Response.json({ data: { data: [
            { station_name: '集宁南', start_time: '08:00' },
            { station_name: '二连', arrive_time: '12:00' },
        ] } })
    for (const mileage of [null, 10]) {
        const database = { version: '20261105', trains: new Map([['6856/6857', {
            train: '6856/6857', stops: [
                { station: '集宁南', mileage: 0, isTurn: true },
                { station: '二连', mileage, isTurn: true },
            ],
        }]]) }
        const result = await queryTrainInfo('6856', date, fetchImpl, async () => database)
        assert.deepEqual(result.stops.map(stop => stop.isTurn), [true, true])
    }
    const unmatched = { trains: new Map([['6856/6857', {
        train: '6856/6857', stops: [{ station: '其他站', isTurn: true }],
    }]]) }
    const result = await queryTrainInfo('6856', date, fetchImpl, async () => unmatched)
    assert.ok(result.stops.every(stop => stop.isTurn == null))
})

test('在线接口按现行号段校验完整车次', () => {
  for (const train of ['1461', 'G01', 'C4699', 'Y999', 'Y1000', 'Z1999', 'V6000']) {
    assert.notEqual(validateTrainQuery({ train, date }), '', train)
  }
  for (const train of ['C7001', 'C7799', 'c7998', 'Y998', 'Y1001', 'X9998']) {
    assert.equal(validateTrainQuery({ train, date }), '', train)
  }
})
