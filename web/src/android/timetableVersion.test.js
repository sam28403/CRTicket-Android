import test from 'node:test'
import assert from 'node:assert/strict'
import { stationArchive } from './railway/fixtures/stationArchive.js'

test('启动后台核对文件，普通读取不阻塞，严格校验共用请求', async () => {
    const calls = []
    const started = Promise.withResolvers()
    const tag = '"startup"'
    globalThis.window = {
        CRTicketAndroid: {
            configuration: () => '{}',
            request(id, method, url, payload) {
                calls.push({ method, url, payload })
                if (calls.length === 1) {
                    const chunk = Buffer.from(stationArchive()).toString('base64')
                    window.crticketBinaryChunk(id, { chunk })
                    window.crticketApiResult(id, { binary: true, status: 200, etag: tag })
                } else started.resolve(id)
            },
        },
    }
    try {
        const { initializeTimetableVersion } = await import('./timetableVersion.js')
        const { loadLltDatabase } = await import('./railway/lltLoader.js')
        const current = await loadLltDatabase()
        globalThis.CRTicketDeveloper = { networkEnabled: () => false }
        initializeTimetableVersion()
        globalThis.CRTicketDeveloper = { lltAutoUpdate: () => false }
        initializeTimetableVersion()
        await new Promise(resolve => setImmediate(resolve))
        assert.equal(calls.length, 1)

        delete globalThis.CRTicketDeveloper
        initializeTimetableVersion()
        const id = await started.promise
        const checking = loadLltDatabase.fresh()
        assert.equal(await window.crticketTimetableVersion(), current.version)
        assert.equal(calls.length, 2)
        assert.deepEqual(calls[1], {
            method: 'GET', url: 'http://down.lltskb.com/an.db', payload: tag,
        })
        window.crticketApiResult(id, { binary: true, status: 304, etag: tag })
        assert.equal(await checking, current)
        assert.equal(loadLltDatabase.revision, 1)
    } finally {
        delete globalThis.CRTicketDeveloper
        delete globalThis.window
    }
})
