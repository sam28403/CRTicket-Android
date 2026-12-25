package cc.samlab.ticket

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cc.samlab.ticket.ui.railfan.VehicleArtworkOverrides
import cc.samlab.ticket.ui.railfan.VehicleHistory
import cc.samlab.ticket.ui.railfan.VehicleQueryRepository
import cc.samlab.ticket.ui.railfan.readVehicleCarouselCatalog
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VehicleArtworkDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun verifiedRangesUseTheReviewedArtwork() {
        val rules = VehicleArtworkOverrides.load(context)
        val examples = mapOf(
            "CR450AF0201" to "CR450AF-J", "CR450BF0501" to "CR450BF-J",
            "CR400BF-J-0001" to "CR400BF-J-0001", "CR400BFJ0003" to "CR400BF-J-0003",
            "CR200J1087" to "CR200J-G", "CR200J5079" to "CR200J-G",
            "CR200J9103" to "CR200J-J", "CR200JB4004" to "CR200JK",
            "CRH6A0414" to "CRH6A-C", "CRH6A0429" to "CRH6A-C",
            "CRH6A0436" to "CRH6A-C", "CRH6A0611" to "CRH6A-C",
            "CRH6A0623" to "CRH6A-C", "CRH6AA0212" to "CRH6A-CD",
            "CRH6AA0901" to "CR200AFs1", "CRH6AA0912" to "CR200AFs1",
            "CRH6FA0913" to "CRH6A-AZ", "CRH6FA0919" to "CRH6A-AZ",
            "CR200J4004" to "CR200JK", "CR200J4005" to "CR200JK",
            "CRH380A0251" to "CRH380M", "CRH380A0259" to "CRH380M",
            "CRH1B1076" to "CRH1E", "CRH1B1080" to "CRH1E",
            "CRH1E1233" to "CRH1A-A", "CRH2B2466" to "CRH2A",
            "CRH2B4105" to "CRH2A", "CRH2A2460" to "CRH2G",
            "CRH2E2461" to "CRH2G", "CRH2E2462" to "CRH2G",
            "CRH2E2463" to "CRH2E", "CRH5G5229" to "CRH5G",
            "CRH6A0624" to "CRH6A-B", "CRH6A4132" to "CRH6A-D",
            "CRH6A0218" to "CRH6A-CD", "CRH6AA0655" to "CRH6A-CD",
            "CRH6FA0673" to "CRH6A-B", "CRH6AA0220" to "CR200AFs1",
            "CRH6F0232" to "CRH6A-AZ", "CR200J2048" to "CR200J2",
            "CR200J3005" to "CR200J2", "CR200J1093" to "CR200J2",
            "CR400BFA0306" to "CR400BF-E", "CJ60701" to "CJ6s",
        )
        examples.forEach { (number, file) ->
            assertEquals(number, "/assets/imgs/Trains/Cute/$file.png", rules.resolve(number))
        }
        // Renumbered, rebuilt, open-ended, and adjacent numbers must retain their default version.
        listOf(
            "CRH380A0250", "CRH380A0260", "CRH1B1075", "CRH1B1081",
            "CR200JC4004", "CRH3A0302", "CRH3A0502", "CRH3AA0510",
            "CRH6AA0219", "CRH6AA0674", "CRH6AA0900", "CRH6AA0913",
            "CRH6A0418", "CRH6A0419", "CRH6A0430", "CRH6A0610",
            "CRH6FA0912", "CRH6FA0920", "CR400AF0207", "CR300AF0001", "CR200J1001",
            "CR200J5080", "CR200J9104", "NYJ14007", "NYJ14010",
        ).forEach { assertNull(numberMessage(it), rules.resolve(it)) }
    }

    @Test
    fun carouselKeepsVariantsAndExcludesTaiwanHighSpeedRail() {
        val models = readVehicleCarouselCatalog(context)
        assertEquals(308, models.size)
        assertEquals(286, models.count { it.image != null })
        assertEquals(171, models.mapNotNull { it.image }.distinct().size)
        assertFalse(models.any { it.name in setOf("700T", "N700T", "N700ST") })
        for (name in listOf("CR220J1第二代", "CR220J3第二代")) {
            assertNull(models.single { it.name == name }.image)
        }
    }

    @Test
    fun assignmentLoadsTheExactImageForEachVariant() = runBlocking {
        val cases = mapOf(
            "CR450AF-2001" to "CR450AF-0", "CR450AF-J-0004" to "CR450AF-J",
            "CR450BF-5001" to "CR450BF-0", "CR450BF-J-0005" to "CR450BF-J",
            "cr400af-ex-2568" to "CR400AF-C", "CR400BF-J-0003" to "CR400BF-J-0003",
            "CRH6A-0610" to "CRH6A", "CRH6A-0611" to "CRH6A-C",
            "CRH6A-0624" to "CRH6A-B", "CRH6A-4136" to "CRH6A-D",
            "CRH6A-A-0901" to "CR200AFs1", "CRH6F-A-0919" to "CRH6A-AZ",
            "CR200J-9103" to "CR200J-J", "CR200J-2085" to "CR200J-G",
        )
        for ((number, file) in cases) {
            val row = VehicleHistory(number, "C1", "2026-12-25")
            val expected = VehicleQueryRepository.imagePath("/assets/imgs/Trains/Cute/$file.png")
            assertNotNull(number, expected)
            assertSame(number, expected, VehicleQueryRepository.image(context, row.modelKey, number))
        }
    }

    @Test
    fun userSpecifiedExceptionImagesReallyLoadOnDevice() = runBlocking {
        listOf("CR200J4004", "CRH380A0251", "CRH1B1076").forEach { number ->
            val row = VehicleHistory(number, "", "")
            assertNotNull(number, VehicleQueryRepository.image(context, row.modelKey, number))
        }
    }

    private fun numberMessage(number: String) = "Unexpected override for $number"
}
