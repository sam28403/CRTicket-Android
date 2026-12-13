import { readFile, writeFile } from 'node:fs/promises'
import { gzipSync, gunzipSync } from 'node:zlib'
import { createHash } from 'node:crypto'
import { fileURLToPath } from 'node:url'
import { parseLltArchive } from '../web/src/android/railway/lltParser.js'
import coordinates from '../web/src/utils/maps/stationCoordinates.js'
import { parseStations } from '../web/src/utils/stations.js'
import { attachQuizStationCities } from './quiz-city-catalog.mjs'

const root = new URL('../', import.meta.url)
const target = new URL('app/src/main/assets/quiz-sources.bin', root)
if (process.argv.includes('--cities-only')) {
    const previous = JSON.parse(gunzipSync(await readFile(target)).toString('utf8'))
    delete previous.lines
    const source = attachQuizStationCities(previous, parseStations())
    await writeFile(target, gzipSync(JSON.stringify(source), { level: 9 }))
    console.log(JSON.stringify({ cities: new Set(source.stations.map(row => row[3]).filter(Boolean)).size,
        cityStations: source.stations.filter(row => row[3]).length }))
    process.exit(0)
}
async function download(url) {
    const response = await fetch(url, { signal: AbortSignal.timeout(45000) })
    if (!response.ok) throw new Error(`Source HTTP ${response.status}: ${url}`)
    return new Uint8Array(await response.arrayBuffer())
}

const archiveArg = process.argv.find(arg => arg.startsWith('--archive='))?.slice(10)
const bytes = archiveArg ? await readFile(archiveArg) : await download('http://down.lltskb.com/an.db')
const database = parseLltArchive(bytes)
const official = new Set(parseStations().map(row => row.name))
const stationRows = [...official].sort().flatMap(name => coordinates[name]
    ? [[name, ...coordinates[name]]] : [])
const minutes = (clock, day) => clock == null ? null
    : day * 1440 + Number(clock.slice(0, 2)) * 60 + Number(clock.slice(3))
const source = {
    schema: 1,
    version: database.version,
    archiveSha256: createHash('sha256').update(bytes).digest('hex'),
    timetableSource: 'http://down.lltskb.com/an.db',
    coordinateSource: 'OpenStreetMap / existing audited station coordinate catalog',
    stations: stationRows,
    trains: [...database.trains.values()].map(item => ({
        train: item.train, schedule: item.schedule,
        stops: item.stops.map(stop => [
            stop.station,
            minutes(stop.arrival, stop.arrivalDay),
            minutes(stop.departure, stop.departureDay),
            stop.mileage,
        ]),
    })),
    routes: database.routing,
}
// Android's asset merger transparently expands .gz files and strips the extension.
const output = gzipSync(JSON.stringify(attachQuizStationCities(source, parseStations())), { level: 9 })
await writeFile(target, output)
console.log(JSON.stringify({
    target: fileURLToPath(target), version: source.version, bytes: output.length,
    stations: stationRows.length, trains: source.trains.length, routes: source.routes.length,
}))
