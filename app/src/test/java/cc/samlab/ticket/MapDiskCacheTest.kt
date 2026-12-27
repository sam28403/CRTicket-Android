package cc.samlab.ticket

import cc.samlab.ticket.web.MapDiskCache
import cc.samlab.ticket.web.MapResource
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MapDiskCacheTest {
    @get:Rule val folder = TemporaryFolder()
    private val tile = MapResource("image/png", mapOf("test" to "ok"), byteArrayOf(1, 2))

    @Test fun repeatedReadsUseDiskUntilCleared() {
        val root = folder.root
        val url = "https://tile.openstreetmap.org/3/2/1.png"
        MapDiskCache.load(root, url) { tile }
        val hit = MapDiskCache.load(root, url) { error("unexpected request") }
        assertArrayEquals(tile.bytes, hit.bytes)
        assertEquals(tile.mime, hit.mime)
        assertEquals(tile.headers, hit.headers)
        assertSame(tile, MapDiskCache.load(root, "$url?other") { tile })
        MapDiskCache.clear(root)
        assertFalse(MapDiskCache.directory(root).exists())
        assertSame(tile, MapDiskCache.load(root, url) { tile })
    }

    @Test fun failureAndInFlightClearNeverPopulateCache() {
        val root = folder.root
        val url = "https://openrailwaymap.app/style.json"
        assertTrue(runCatching { MapDiskCache.load(root, url) { error("offline") } }.isFailure)
        MapDiskCache.load(root, url) {
            MapDiskCache.clear(root)
            tile
        }
        assertFalse(MapDiskCache.directory(root).exists())
    }
}
