import test from 'node:test'
import assert from 'node:assert/strict'
import { setTimeout as delay } from 'node:timers/promises'
import { zipSync } from 'fflate'
import { createLltLoader } from './lltLoader.js'
import { listLltTrains } from './lltList.js'
import { listLltStation } from './stationLlt.js'
import { lltTrainDetail } from './lltDetail.js'

function dictionary(names) {
    const count = Buffer.alloc(2)
    count.writeUInt16BE(names.length)
    return Buffer.concat([count, ...names.map(name => {
        const bytes = Buffer.from(name)
        const length = Buffer.alloc(2)
        length.writeUInt16BE(bytes.length)
        return Buffer.concat([length, bytes])
    })])
}

function archive(version = '20261004', updateFiles = () => {}) {
    const files = Object.fromEntries(Array.from({ length: 20 }, (_, i) => [`T${i}.dat`, new Uint8Array()]))
    files['t.i'] = dictionary(['G1'])
    files['s.i'] = dictionary(['北京南', '上海虹桥'])
    files['ver.txt'] = Buffer.from(version)
    const record = Buffer.alloc(31)
    record.writeUInt16BE(2, 15)
    record.set([0, 0, 8, 0, 0, 0, 0], 17)
    record.set([0, 1, 12, 30, 0, 5, 43], 24)
    files['T0.dat'] = record
    updateFiles(files)
    return zipSync(files)
}

test('phone loader merges downloads and persists a reusable archive', async () => {
    let saved
    let requests = 0
    const store = {
        readArchive: async () => saved,
        writeArchive: async value => { saved = value },
    }
    const fetchImpl = async url => {
        requests++
        return new Response(archive())
    }
    const load = createLltLoader(fetchImpl, store)
    const [first, second] = await Promise.all([load(), load()])
    assert.equal(first, second)
    assert.equal(requests, 1)
    assert.equal(saved.bytes instanceof Uint8Array, true)
    const offline = createLltLoader(() => assert.fail('Fresh phone cache must work without network'), store)
    assert.equal((await offline()).trains.get('G1').stops[1].mileage, 1318)
    assert.equal(offline.archiveKey, load.archiveKey)
})

test('推荐缓存随实际下载更新，校验未变化时保留原键', async () => {
    let version = '20270101'
    let unchanged = true
    const updates = []
    const load = createLltLoader(async (_, { headers }) => {
        if (unchanged && headers?.['If-None-Match'] === version) return new Response(null, { status: 304 })
        return new Response(archive(version), { headers: { etag: version } })
    }, emptyStore, undefined, { onUpdate: () => updates.push(load.archiveKey) })
    await load()
    const first = load.archiveKey
    await load.refresh()
    assert.equal(load.archiveKey, first)
    unchanged = false
    await load.refresh()
    assert.equal(load.archiveKey, first)
    version = '20270102'
    await load.refresh()
    assert.notEqual(load.archiveKey, first)
    assert.deepEqual(updates, [first, load.archiveKey])
})

test('official archive fallback works when the primary archive cannot be reached', async () => {
    const urls = []
    const load = createLltLoader(async url => {
        urls.push(url)
        if (url.startsWith('http://down.')) throw new Error('Offline')
        return new Response(archive())
    }, { readArchive: async () => null, writeArchive: async () => {} })
    assert.equal((await load()).version, '20261004')
    assert.deepEqual(urls, ['http://down.lltskb.com/an.db', 'http://223.107.87.50:8011/an.db'])
})

const emptyStore = { readArchive: async () => null, writeArchive: async () => {} }

test('倒置开行日期保留原始时刻、里程和日期，但不匹配任何开行日', async () => {
    const bytes = archive('20261212', files => {
        files['t.i'] = dictionary(['G1012', 'G1'])
        const inverted = files['T0.dat']
        const regular = Buffer.from(inverted)
        inverted.set([0x6c, 0x52, 0x54, 0x09, 0x6b, 0x52, 0x54, 0x09], 5)
        regular.set([0x6b, 0x52, 0x54, 0x09, 0x6c, 0x52, 0x54, 0x09], 5)
        regular[1] = 1
        files['T0.dat'] = Buffer.concat([inverted, regular])
    })
    const load = createLltLoader(undefined, emptyStore, async () => bytes, { autoUpdate: () => false })
    const database = await load()
    const { schedule, stops } = database.trains.get('G1012')
    assert.equal(schedule.startDate, '2026-12-28')
    assert.equal(schedule.endDate, '2026-12-27')
    assert.equal(stops[0].departure, '08:00')
    assert.equal(stops.at(-1).mileage, 1318)
    for (const date of ['2026-12-27', '2026-12-28']) {
        assert.deepEqual(lltTrainDetail(database, 'G1012', date).stops, [])
        assert.equal(lltTrainDetail(database, 'G1', date).stops.length, 2)
        const trains = listLltTrains(database, date).trains.map(row => row.train)
        assert.ok(trains.includes('G1'))
        assert.ok(!trains.includes('G1012'))
        assert.deepEqual(listLltStation(database, '北京南', date).map(row => row.train), ['G1'])
    }
})

test('补录车次按始发日期进入列表和大屏，手动导入保留原始内容', async () => {
    const noNetwork = { autoUpdate: () => false }
    const bundled = createLltLoader(undefined, emptyStore, async () => archive(), noNetwork)
    const database = await bundled()
    for (const code of ['V4', 'V24']) {
        const date = code === 'V4' ? '2026-12-07' : '2026-12-04'
        assert.ok(listLltTrains(database, date).trains.some(item => item.train === code))
        assert.ok(listLltStation(database, '二连', date).some(item => item.train === code && item.departure === '02:00'))
        assert.ok(!listLltTrains(database, '2027-06-21').trains.some(item => item.train === code))
    }
    const imported = createLltLoader(undefined, {
        readArchive: async () => ({ bytes: archive(), imported: true }),
    }, undefined, noNetwork)
    assert.equal((await imported()).trains.has('V4'), false)
    assert.equal((await imported()).trains.has('C395'), false)
})

test('杭绍甬城际按始发日补录，双向及短途列车从始发站起算里程', async () => {
    const load = createLltLoader(undefined, emptyStore, async () => archive(), { autoUpdate: () => false })
    const database = await load()
    const expected = {
        C387: 129, C389: 108, C390: 108, C391: 64, C392: 36, C393: 64,
        C394: 144, C395: 144, C396: 144, C397: 144, C398: 64, C399: 64, C400: 96,
    }
    for (const date of ['2026-12-27', '2026-12-28', '2027-06-14', '2027-06-15']) {
        const rows = listLltTrains(database, date).trains.filter(row => row.train in expected)
        const active = date === '2026-12-28' || date === '2027-06-14'
        assert.deepEqual(rows.map(row => row.train), active ? Object.keys(expected) : [])
        for (const row of rows) assert.equal(row.mileage, expected[row.train])
    }
    const date = '2027-01-05'
    const stops = train => lltTrainDetail(database, train, date).stops
    assert.deepEqual(stops('C394').map(stop => stop.mileage), [0, 48, 80, 104, 108, 118, 129, 144])
    assert.deepEqual(stops('C395').map(stop => stop.mileage), [0, 15, 26, 36, 40, 64, 96, 144])
    assert.equal(stops('C395')[4].stay, 1)
    assert.equal(listLltStation(database, '钱清', date).some(row => row.train === 'C396'), false)
    const keqiao = listLltStation(database, '柯桥', date).find(row => row.train === 'C396')
    assert.deepEqual([keqiao.arrival, keqiao.departure], ['14:49', '14:50'])
})

test('cleaning a protected import preserves its parsed database and publishes the version once', async () => {
    let reads = 0
    let publishes = 0
    const load = createLltLoader(undefined, {
        readArchive: async () => { reads++; return { bytes: archive(), imported: true } },
        clearArchive: async () => {},
    }, undefined, { autoUpdate: () => false, publish: () => { publishes++ } })
    const first = await load()
    await load()
    await load.clear()
    assert.equal(await load(), first)
    assert.equal(reads, 1)
    assert.equal(publishes, 1)
})

test('network master switch prevents automatic timetable checks while preserving offline data', async () => {
    const original = globalThis.CRTicketDeveloper
    try {
        globalThis.CRTicketDeveloper = { networkEnabled: () => false, lltAutoUpdate: () => true }
        const load = createLltLoader(() => assert.fail('Network switch is off'), {
            readArchive: async () => ({ bytes: archive('20111102'), checkedAt: 0 }),
        })
        assert.equal((await load()).version, '20111102')
        assert.equal((await load.fresh()).version, '20111102')
    } finally {
        if (original === undefined) delete globalThis.CRTicketDeveloper
        else globalThis.CRTicketDeveloper = original
    }
})

test('manual mode never downloads, including fresh and restart after cache cleaning', async () => {
    let saved = { bytes: archive('20111102'), checkedAt: 0, imported: true }
    const store = {
        readArchive: async () => saved,
        writeArchive: async value => { saved = value },
        clearArchive: async () => { if (!saved?.imported) saved = null },
    }
    const options = { autoUpdate: () => false }
    const offline = () => assert.fail('Manual mode must not use the network')
    const load = createLltLoader(offline, store, undefined, options)
    assert.equal((await load.fresh()).version, '20111102')
    assert.equal((await load.refresh()).version, '20111102')
    await load.clear()
    assert.equal((await load()).version, '20111102')
    const restarted = createLltLoader(offline, store, undefined, options)
    assert.equal((await restarted()).version, '20111102')
})

test('validated imports replace the active archive and publish the actual version', async () => {
    let saved = { bytes: archive(), checkedAt: 0 }
    let published
    const load = createLltLoader(undefined, {
        readArchive: async () => saved,
        writeArchive: async value => { saved = value },
    }, undefined, { autoUpdate: () => false, publish: value => { published = value.version } })
    await load()
    await load.importArchive(archive('20111102'))
    assert.equal((await load()).version, '20111102')
    assert.equal(saved.imported, true)
    assert.equal(published, '20111102')
    const original = saved
    await assert.rejects(load.importArchive(new Uint8Array([1, 2, 3])))
    assert.equal(saved, original)
    assert.equal((await load()).version, '20111102')
})

test('failed persistence preserves the active database, and automatic mode refuses imports', async () => {
    let enabled = false
    const load = createLltLoader(undefined, {
        readArchive: async () => ({ bytes: archive(), checkedAt: 0 }),
        writeArchive: async () => { throw new Error('Storage full') },
    }, undefined, { autoUpdate: () => enabled })
    await load()
    await assert.rejects(load.importArchive(archive('20111102')), /Storage full/)
    assert.equal((await load()).version, '20261004')
    enabled = true
    await assert.rejects(load.importArchive(archive('20111102')), /关闭自动更新/)
})

test('an in-flight download cannot overwrite a manual import after updates are disabled', async () => {
    let enabled = true
    let release
    let downloading
    const started = new Promise(resolve => { downloading = resolve })
    const gate = new Promise(resolve => { release = resolve })
    let saved = { bytes: archive('20261003'), checkedAt: 0 }
    const load = createLltLoader(async url => {
        downloading()
        await gate
        return new Response(archive())
    }, {
        readArchive: async () => saved,
        writeArchive: async value => { saved = value },
    }, undefined, { autoUpdate: () => enabled })
    await load()
    await started
    enabled = false
    const imported = load.importArchive(archive('20111102'))
    release()
    await imported
    assert.equal((await load()).version, '20111102')
    assert.equal(saved.imported, true)
})

test('failed phone downloads retry immediately and merge concurrent retry requests', async () => {
    const urls = []
    let failing = true
    const load = createLltLoader(async url => {
        urls.push(url)
        if (failing) throw new DOMException('下载超时', 'TimeoutError')
        return new Response(archive())
    }, emptyStore)
    const failures = await Promise.allSettled([load(), load()])
    assert.ok(failures.every(result => result.status === 'rejected'))
    assert.equal(urls.length, 3)

    failing = false
    const [first, second] = await Promise.all([load(), load()])
    assert.equal(first.version, '20261004')
    assert.equal(first, second)
    assert.equal(await load(), first)
    assert.equal(urls.length, 4)
})

function delayedArchive(signal) {
    return new Response(new ReadableStream({
        async start(controller) {
            try {
                await delay(60, undefined, { signal })
                controller.enqueue(archive())
                controller.close()
            } catch {
                controller.error(signal.reason)
            }
        },
    }))
}

test('slow phone archive body uses the first host deadline', async () => {
    const load = createLltLoader(async (url, options) => {
        assert.equal(options.timeout, 30000)
        return delayedArchive(options.signal)
    }, emptyStore)
    assert.equal((await load()).version, '20261004')
})

test('whole phone load deadline aborts fallback body and allows the next query to retry', async context => {
    const timeout = AbortSignal.timeout
    const deadline = context.mock.method(AbortSignal, 'timeout', milliseconds =>
        timeout(milliseconds === 90000 ? 20 : 2000))
    let slow = true
    let fallbackCalls = 0
    const load = createLltLoader(async (url, options) => {
        if (!slow) return new Response(archive())
        if (url.startsWith('http://down.lltskb.com')) throw new TypeError('fetch failed')
        if (url.startsWith('https:')) throw new Error('GitHub offline')
        fallbackCalls++
        return delayedArchive(options.signal)
    }, emptyStore)
    await assert.rejects(load(), { name: 'TimeoutError' })
    assert.equal(fallbackCalls, 1)
    // The retry checks recovery, not whether parsing can finish within the simulated 20 ms.
    deadline.mock.restore()
    slow = false
    assert.equal((await load()).version, '20261004')
})

test('cleanup removes the persisted archive and forces the next query to download', async () => {
    let saved = { bytes: archive(), checkedAt: Date.now() }
    let requests = 0
    const load = createLltLoader(async url => {
        requests++
        return new Response(archive())
    }, {
        readArchive: async () => saved,
        writeArchive: async value => { saved = value },
        clearArchive: async () => { saved = undefined },
    })
    const first = await load()
    assert.equal(requests, 0)
    await load.clear()
    assert.equal(saved, undefined)
    const next = await load()
    assert.notEqual(next, first)
    assert.equal(requests, 1)
    assert.ok(saved.bytes.byteLength > 0)
})

test('cleanup waits for initialization and prevents an old read from restoring memory', async () => {
    let resolveRead
    let saved = { bytes: archive(), checkedAt: Date.now() }
    const load = createLltLoader(() => assert.fail('No download expected'), {
        readArchive: () => new Promise(resolve => { resolveRead = resolve }),
        writeArchive: async () => {},
        clearArchive: async () => { saved = undefined },
    })
    const loading = load()
    const rejected = assert.rejects(loading, { name: 'AbortError' })
    await delay(0)
    const clearing = load.clear()
    resolveRead(saved)
    await Promise.all([rejected, clearing])
    assert.equal(saved, undefined)
})

test('cleanup aborts a download and does not let it repopulate the archive', async () => {
    let started
    const downloading = new Promise(resolve => { started = resolve })
    let saved
    const load = createLltLoader(async (url, options) => {
        started()
        return new Promise((resolve, reject) => {
            if (options.signal.aborted) reject(options.signal.reason)
            else options.signal.addEventListener('abort', () => reject(options.signal.reason), { once: true })
        })
    }, {
        readArchive: async () => null,
        writeArchive: async value => { saved = value },
        clearArchive: async () => { saved = undefined },
    })
    const rejected = assert.rejects(load(), { name: 'AbortError' })
    await downloading
    await Promise.all([load.clear(), rejected])
    assert.equal(saved, undefined)
})


test('quiz fresh load rejects failed online checks even with a usable cached archive', async () => {
    let online = false
    const load = createLltLoader(async url => {
        if (!online) throw new Error('offline')
        return new Response(archive())
    }, { readArchive: async () => ({ bytes: archive(), checkedAt: Date.now() }),
        writeArchive: async () => {} })
    assert.equal((await load()).version, '20261004')
    await assert.rejects(load.fresh(), /offline/)
    online = true
    assert.equal((await load.fresh()).version, '20261004')
})

test('resuming automatic updates replaces a manual archive even with the same version date', async () => {
    let enabled = false
    let saved = { bytes: archive(), imported: true, checkedAt: 0 }
    const requests = []
    const load = createLltLoader(async url => {
        requests.push(url)
        return new Response(archive())
    }, {
        readArchive: async () => saved,
        writeArchive: async archive => { saved = archive },
    }, undefined, { autoUpdate: () => enabled })

    const manual = await load()
    enabled = true
    assert.notEqual(await load.fresh(), manual)
    assert.equal(saved.imported, undefined)
    assert.deepEqual(requests, ['http://down.lltskb.com/an.db'])
})


test('bundled timetable works on first launch while the network is unavailable', async () => {
    let reads = 0
    const load = createLltLoader(async () => { throw new Error('Offline') }, emptyStore,
        async () => { reads++; return archive() })
    assert.equal((await load()).version, '20261004')
    assert.equal((await load()).trains.get('G1').stops.length, 2)
    assert.equal(reads, 1)
    await assert.rejects(load.fresh(), /Offline/)
})

test('saved phone archive takes priority over the bundled snapshot', async () => {
    const load = createLltLoader(() => assert.fail('Fresh cache needs no download'), {
        readArchive: async () => ({ bytes: archive(), checkedAt: Date.now() }),
    }, () => assert.fail('Existing data must not be replaced by the bundle'))
    assert.equal((await load()).version, '20261004')
})

test('corrupt saved cache falls back to the bundle and clearing restores it', async () => {
    let reads = 0
    const load = createLltLoader(async () => { throw new Error('Offline') }, {
        readArchive: async () => ({ bytes: new Uint8Array([1]), checkedAt: 0 }),
        clearArchive: async () => {},
    }, async () => { reads++; return archive() })
    assert.equal((await load()).version, '20261004')
    await load.clear()
    assert.equal((await load()).version, '20261004')
    assert.equal(reads, 2)
})

test('invalid bundle falls back to a successful online download', async () => {
    const load = createLltLoader(async url => new Response(archive()), emptyStore,
    async () => new Uint8Array([1]))
    assert.equal((await load()).version, '20261004')
})


test('bundled snapshot is immediately available while a newer archive is persisted', async () => {
    let saved
    const load = createLltLoader(async url => new Response(archive()), {
        readArchive: async () => null,
        writeArchive: async value => { saved = value },
    }, async () => archive('20261003'))
    assert.equal((await load()).version, '20261003')
    assert.equal((await load.fresh()).version, '20261004')
    assert.ok(saved.bytes.length > 0)
    assert.equal((await load()).version, '20261004')
})
