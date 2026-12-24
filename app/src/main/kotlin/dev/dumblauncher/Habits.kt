package dev.dumblauncher

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** A habit or a to-do. Days a habit was done are stored as day numbers (LocalDate.toEpochDay). */
data class Item(val id: String, val name: String)

/** Days in a row up to today. Not having done it yet today doesn't break the streak. */
fun streak(done: Set<Long>, today: Long): Int {
    val last = if (today in done) today else today - 1
    return generateSequence(last) { it - 1 }.takeWhile { it in done }.count()
}

fun bestStreak(done: Set<Long>): Int = done.maxOfOrNull { streak(done, it) } ?: 0

/** 0 (nothing) to 4 (everything), like the shades on a GitHub contribution graph. */
fun shade(done: Int, total: Int): Int = if (total == 0) 0 else (done * 4 + total - 1) / total

/** The first day of a grid of [weeks] columns whose last column is the current week. */
fun gridStart(today: LocalDate, weeks: Int, firstDay: DayOfWeek): LocalDate =
    today.with(TemporalAdjusters.previousOrSame(firstDay)).minusWeeks(weeks - 1L)

/** To-dos due by today first, then undated ones, then later dates in order. */
fun sortByDue(todos: List<Item>, today: Long, dueOf: (String) -> Long?): List<Item> =
    todos.sortedBy { todo -> dueOf(todo.id)?.let { if (it <= today) it - today - 1 else it - today } ?: 0 }

fun minutesText(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}

fun encodeItems(items: List<Item>): String =
    items.joinToString("\n") { "${it.id}\t${it.name.replace(Regex("\\s+"), " ")}" }

fun decodeItems(text: String): List<Item> =
    text.split("\n").filter { it.isNotEmpty() }.map { Item(it.substringBefore('\t'), it.substringAfter('\t')) }
