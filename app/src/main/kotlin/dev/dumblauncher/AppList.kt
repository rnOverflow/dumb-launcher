package dev.dumblauncher

/** One launchable app. [key] identifies it across restarts: component name + profile number. */
data class App(val key: String, val label: String)

fun <T> List<T>.moved(from: Int, to: Int): List<T> =
    toMutableList().apply { add(to, removeAt(from)) }

/** The chosen apps in the user's order, skipping any that are no longer installed. */
fun pickInOrder(apps: List<App>, order: List<String>): List<App> {
    val byKey = apps.associateBy { it.key }
    return order.mapNotNull { byKey[it] }
}

/** A–Z, or names starting with [query] first when searching. */
fun searchApps(apps: List<App>, query: String, hidden: Set<String>, showHidden: Boolean): List<App> {
    val q = query.trim()
    return apps
        .filter { (showHidden || it.key !in hidden) && it.label.contains(q, ignoreCase = true) }
        .sortedWith(
            compareBy<App> { !it.label.startsWith(q, ignoreCase = true) }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.label },
        )
}
