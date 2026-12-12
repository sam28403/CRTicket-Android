package cc.samlab.ticket.ui.railfan

internal data class RailwayLineStop(val name: String, val kilometres: String?)

internal val railwayLineAliases = mapOf(
    "巢马城际" to "巢马高铁",
    "淮宿蚌高铁" to "淮蚌高铁",
    "淮宿蚌城际" to "淮蚌高铁",
    "京港高速线商合段" to "京港商合段",
)

internal fun matchingRailwayLines(lines: List<String>, input: String): List<String> {
    val keyword = input.trim()
    if (keyword.isEmpty()) return emptyList()
    val common = listOf("京沪线", "京广线", "京哈线", "京九线")
    val aliases = railwayLineAliases.filterKeys { it.contains(keyword, ignoreCase = true) }.values
    val exactMatch = railwayLineAliases[keyword] ?: keyword
    return lines.filter { it.contains(keyword, ignoreCase = true) || it in aliases }
        .sortedWith(
            compareBy<String> { it != exactMatch }
                .thenBy { !it.startsWith(keyword) }
                .thenBy { common.indexOf(it).takeIf { index -> index >= 0 } ?: Int.MAX_VALUE },
        )
}
