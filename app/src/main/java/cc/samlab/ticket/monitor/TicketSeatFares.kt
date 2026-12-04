package cc.samlab.ticket.monitor

import org.json.JSONArray
import org.json.JSONObject

internal data class TicketSeatDetail(val key: String, val price: Int, val count: Int)

internal object TicketSeatFares {
    private val seatPattern = Regex("(?:[A-Z0-9][0-9]{9})+")
    private val berthPattern = Regex("(?:[A-Z0-9][0-9]{6})+")

    // 12306 amounts are encoded in tenths of a yuan.
    fun details(fields: List<String>): List<TicketSeatDetail> {
        val detail = fields.getOrNull(39).orEmpty()
        if (!seatPattern.matches(detail)) return emptyList()
        return detail.chunked(10).mapNotNull { part ->
            val encoded = part.substring(6).toInt()
            val standing = encoded >= 3000
            val key = (if (standing) "standing" else TicketSeats.keyFor(part[0]))
                ?: return@mapNotNull null
            TicketSeatDetail(key, part.substring(1, 6).toInt(), if (standing) encoded - 3000 else encoded)
        }
    }

    fun fares(details: List<TicketSeatDetail>, seats: Map<String, String>): JSONObject =
        JSONObject().apply {
            details.filter { it.price > 0 && TicketSeats.known(seats[it.key]) }
                .groupBy({ it.key }, { it.price })
                .forEach { (key, prices) -> put(key, JSONArray(prices.distinct().sorted().map { it / 10.0 })) }
        }

    fun berths(fields: List<String>, seats: Map<String, String>): JSONObject {
        val detail = fields.getOrNull(53).orEmpty()
        if (!berthPattern.matches(detail)) return JSONObject()
        return JSONObject().apply {
            detail.chunked(7).mapNotNull { part ->
                val code = part[0]
                val positions = when (code) {
                    in "3J" -> "123"
                    in "456AFHI" -> "13"
                    else -> ""
                }
                val key = TicketSeats.keyFor(code) ?: return@mapNotNull null
                val price = part.substring(2).toInt()
                if (part[1] !in positions || price <= 0 || !TicketSeats.known(seats[key])) {
                    return@mapNotNull null
                }
                key to (part[1].digitToInt() to price)
            }.groupBy({ it.first }, { it.second }).forEach { (key, berths) ->
                val prices = berths.distinct()
                    .sortedWith(compareByDescending<Pair<Int, Int>> { it.first }.thenBy { it.second })
                    .map { (level, price) -> JSONObject().put("level", level).put("price", price / 10.0) }
                put(key, JSONArray(prices))
            }
        }
    }

    fun labelOverrides(fields: List<String>): JSONObject {
        val types = fields.getOrNull(35).orEmpty()
        return JSONObject().apply {
            if ('7' in types && 'M' !in types) put("first", "7")
            if ('8' in types && 'O' !in types && 'S' !in types) put("second", "8")
        }
    }
}
