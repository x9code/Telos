// Compose uses PascalCase and the shared Telos package across feature directories.
@file:Suppress("InvalidPackageDeclaration", "WildcardImport", "FunctionNaming")

package site.hellodeepak.telos

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import java.time.LocalDate

private const val THREE_DAYS = 3
private const val MAX_NAME = 80
private const val LEVEL_COUNT = 3
private const val LEVEL_WEIGHT = 9
private const val INTEREST_BONUS = 14
private const val SHORT_LESSON = 6
private const val MEDIUM_LESSON = 15
private const val LONG_LESSON = 32

@Composable internal fun ProfileControls(s: State, vm: Session) {
    var name by remember { mutableStateOf(s.value("name")) }
    Field("Display name", name) {
        name = it.take(MAX_NAME)
        vm.set("name", name)
    }
    Section("Experience")
    Experience(s, vm)
    Section("Daily intention")
    Commitment(s, vm)
    Section("Learning goals")
    Multi("intent", goals, s, vm)
    Section("Interests")
    Interests(s, vm)
    Section("Philosophical schools")
    Multi("schools", s.book.chapters.map { it.school }.distinct(), s, vm)
    Section("Favorite philosophers")
    Multi("favorites", s.book.chapters.map { it.name }, s, vm)
    Link("Repeat onboarding") { vm.set("ready", null) }
}

internal fun State.suggestion(index: StudyIndex): StudyText? {
    val pool = index.data.units.filter { value(it.key) != "done" }
    val duration = preferredDuration()
    val level = preferredLevel()
    val interests = listOf("favorites", "interests", "schools", "intent")
        .flatMap { value(it).split("|") }.filter(String::isNotEmpty)
        .flatMap { term ->
            when (term) {
                "Understand myself" -> listOf("self", "mind")
                "Find purpose", "Reflect on life" -> listOf("meaning", "life")
                "Think more clearly" -> listOf("logic", "reason")
                "Develop discipline", "Live more intentionally" -> listOf("virtue", "stoic", "habit")
                "Become more emotionally mature" -> listOf("emotion", "anger")
                "Deal with uncertainty" -> listOf("doubt", "knowledge")
                "Build better relationships" -> listOf("love", "friendship")
                else -> listOf(term.substringAfter("Understand "))
            }
        }
    return pool.minByOrNull { u ->
        val order = index.data.units.filter { it.course == u.course }
        val rank = order.indexOf(u) * LEVEL_COUNT / order.size
        val description = u.author + " " + u.title + " " + index.data.courses[u.course].title +
            " " + u.terms.keys.joinToString()
        val matched = !has("generic") && interests.any { description.contains(it, true) }
        kotlin.math.abs(rank - level) * LEVEL_WEIGHT +
            (duration?.let { kotlin.math.abs(u.minutes - it) } ?: 0) -
            if (matched) INTEREST_BONUS else 0
    }
}

@Composable internal fun CourseControls(s: State, vm: Session) {
    var manage by rememberSaveable { mutableStateOf(false) }
    Item("Manage course progress", "Review completed readings or reset one course") { manage = !manage }
    if (manage) {
        WithStudy { index ->
            index.data.courses.forEachIndexed { i, course ->
                val units = index.data.units.filter { it.course == i }
                val finished = units.count { s.value(it.key) == "done" }
                Text(course.title, fontFamily = serif)
                Meta("$finished of ${units.size} completed")
                if (units.any { s.has(it.key) }) {
                    ResetButton(
                        "Reset progress",
                        "Remove your position and completion marks in ${course.title}? Saved readings stay in Library."
                    ) {
                        vm.runOp { units.forEach { dao.remove(it.key) } }
                    }
                }
                Gap()
            }
        }
    }
}

internal fun State.streak(): Int {
    var day = now.toLocalDate()
    if (!has("minutes:$day")) day = day.minusDays(1)
    var count = 0
    while (has("minutes:$day")) {
        day = day.minusDays(1)
        count++
    }
    return count
}

@Composable internal fun LearningProgress(s: State, go: (String) -> Unit) {
    if (!s.has("noStats")) {
        if (s.has("streaks")) Meta("${s.streak()} day reading streak", accent)
        if (s.number("target") > 0) {
            val count = s.completedToday()
            Meta("Today · $count of ${s.number("target")} readings completed")
        }
    }
    if (s.has("suggest")) {
        WithStudy { index ->
            s.suggestion(index)?.let {
                Item(
                    "Suggested · " + it.title,
                    "${it.minutes} min · " +
                        it.author
                ) { go(it.key) }
            }
        }
    }
    val days = when (s.pref("review")) {
        "Every day" -> 1
        "Every 3 days" -> THREE_DAYS
        "Weekly" -> java.time.DayOfWeek.values().size
        else -> 0
    }
    if (days > 0 && s.now.toLocalDate().toEpochDay() - (s.value("lastRecall").toLongOrNull() ?: 0) >= days) {
        Item("Review due", "Practice with ${s.number("quiz")} recall cards") { go("study:cards") }
    }
}

private fun State.preferredDuration() = when (pref("lessonLength")) {
    "Under 10 min" -> SHORT_LESSON
    "10–20 min" -> MEDIUM_LESSON
    "Over 20 min" -> LONG_LESSON
    else -> value("routine").takeWhile(Char::isDigit).toIntOrNull()
}

private fun State.preferredLevel() = when (pref("difficulty")) {
    "Introductory" -> 0
    "Intermediate" -> 1
    "Advanced" -> 2
    else -> when (value("experience")) {
        "Completely new" -> 0
        "I study philosophy regularly" -> 2
        else -> 1
    }
}

private fun State.completedToday() = rows.count {
    it.value == "done" && (it.id.startsWith("study:") || it.id.startsWith("read:")) &&
        it.stamp.date() == now.toLocalDate().toString()
}
