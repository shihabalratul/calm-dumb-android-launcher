package app.calm.launcher

import java.text.Normalizer

private val marks = Regex("\\p{M}+")
fun plain(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(marks, "").lowercase().trim()

/** Names containing [query], those starting with it first. */
fun <T> search(items: List<T>, query: String, name: (T) -> String): List<T> {
    val q = plain(query)
    if (q.isEmpty()) return items
    return items.filter { q in plain(name(it)) }.sortedBy { if (plain(name(it)).startsWith(q)) 0 else 1 }
}
