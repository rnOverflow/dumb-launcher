package dev.dumblauncher

/** Something to do every day. Days it was done are stored as day numbers (LocalDate.toEpochDay). */
data class Work(val id: String, val name: String)

/** Days in a row up to today. Not having done it yet today doesn't break the streak. */
fun streak(done: Set<Long>, today: Long): Int {
    val last = if (today in done) today else today - 1
    return generateSequence(last) { it - 1 }.takeWhile { it in done }.count()
}

fun doneInLast(days: Int, done: Set<Long>, today: Long): Int =
    done.count { it in (today - days + 1)..today }

fun encodeWork(work: List<Work>): String =
    work.joinToString("\n") { "${it.id}\t${it.name.replace(Regex("\\s+"), " ")}" }

fun decodeWork(text: String): List<Work> =
    text.split("\n").filter { it.isNotEmpty() }.map { Work(it.substringBefore('\t'), it.substringAfter('\t')) }
