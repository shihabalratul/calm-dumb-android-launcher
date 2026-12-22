package app.calm.launcher

const val CLOCK = 0 // Android never hands out widget id 0

data class Item(
    val id: Int,
    val widthDp: Int = 0, // 0 = full width
    val heightDp: Int = 0, // 0 = as tall as it needs
    val original: Boolean = false,
    val swap: Boolean = false,
)

/** One place on home. Several items in it are switched by swiping. */
data class Slot(val items: List<Item>, val at: Int = 0) {
    val current get() = items[at]
    fun turned(step: Int) = copy(at = Math.floorMod(at + step, items.size))
}

fun List<Slot>.without(id: Int): List<Slot> = mapNotNull { s ->
    if (s.items.none { it.id == id }) return@mapNotNull s
    val left = s.items.filter { it.id != id }
    if (left.isEmpty()) null else Slot(left, s.at.coerceAtMost(left.size - 1))
}

fun List<Slot>.withOwnPlace(item: Item): List<Slot> = without(item.id) + Slot(listOf(item))

/** Puts [item] in the same place as the widget [otherId]. */
fun List<Slot>.sharing(item: Item, otherId: Int): List<Slot> = without(item.id).map { s ->
    if (s.items.any { it.id == otherId }) Slot(s.items + item, s.items.size) else s
}

fun List<Slot>.updated(item: Item): List<Slot> =
    map { s -> s.copy(items = s.items.map { if (it.id == item.id) item else it }) }

fun List<Slot>.find(id: Int): Item? = firstNotNullOfOrNull { s -> s.items.find { it.id == id } }

fun List<Slot>.encode() = joinToString("|") { s ->
    "${s.at}:" + s.items.joinToString(";") { "${it.id},${it.widthDp},${it.heightDp},${it.original},${it.swap}" }
}

fun decodeSlots(text: String): List<Slot> = try {
    text.split("|").filter { it.isNotEmpty() }.map { s ->
        val (at, items) = s.split(":")
        val list = items.split(";").map { i ->
            val p = i.split(",")
            Item(p[0].toInt(), p[1].toInt(), p[2].toInt(), p[3].toBooleanStrict(), p[4].toBooleanStrict())
        }
        Slot(list, at.toInt().coerceIn(0, list.size - 1))
    }
} catch (_: RuntimeException) { emptyList() }

/** Grid cells a widget asks for, by Android's own sizing rule. */
fun cells(minDp: Int) = ((minDp + 30 + 69) / 70).coerceAtLeast(1)

/**
 * Whether a widget's light and dark should be swapped to suit the theme.
 * [cover] is how much of it is opaque, [light] the average brightness of that part, both 0 to 1.
 */
fun shouldInvert(cover: Float, light: Float, lightTheme: Boolean): Boolean =
    if (cover > 0.2f) (light > 0.5f) != lightTheme // it has a background, which should match ours
    else cover > 0f && (light > 0.5f) == lightTheme // only text, which should stand out
