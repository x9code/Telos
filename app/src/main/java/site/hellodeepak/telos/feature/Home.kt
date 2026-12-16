package site.hellodeepak.telos

import android.content.Intent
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
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.*
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

@Composable fun Brand() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.sun), null, Modifier.size(40.dp).scale(1.6f), tint = accent)
        Spacer(Modifier.width(6.dp))
        Text("Telos", fontFamily = serif, fontSize = 26.sp, letterSpacing = (-0.7).sp)
    }
}

@Composable fun Onboarding(s: State, vm: Session) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    androidx.activity.compose.BackHandler(step > 0) { step-- }
    val scroll = rememberScrollState()
    LaunchedEffect(step) { scroll.scrollTo(0) }
    Arrival(step, s.has("still")) {
        Column(Modifier.safeDrawingPadding().verticalScroll(scroll).padding(26.dp)) {
            Gap(48)
            if (step == 0) {
                Gap(48)
                Icon(painterResource(R.drawable.sun), null, Modifier.size(86.dp).offset(x = (-16).dp).scale(1.45f), tint = accent)
                Title("Telos", 48)
                Prose("The art of living deliberately.", 26, 34)
                Gap(12)
                Prose("A quiet space to explore ideas, question assumptions, and discover what matters.")
                Gap(48)
            } else {
                Brand()
                Gap(32)
                when (step) {
                    1 -> {
                        Title("What brings you here?")
                        Multi("intent", listOf("Understand myself", "Find purpose", "Think more clearly", "Explore philosophy", "Become more emotionally mature", "Develop discipline", "Understand happiness", "Deal with uncertainty", "Build better relationships", "Reflect on life", "Live more intentionally", "Simply curious"), s, vm)
                    }
                    2 -> {
                        Title("How familiar are you with philosophy?")
                        Experience(s, vm)
                    }
                    3 -> {
                        Title("How much time would you like to spend?")
                        Commitment(s, vm)
                    }
                    4 -> {
                        Title("What interests you?")
                        Interests(s, vm)
                    }
                    5 -> {
                        Title("A daily reminder?")
                        ReminderControl(s, vm)
                    }
                    else -> {
                        Title("Let’s begin with a question.")
                        Prose(preferred(s).thoughts.first().question, 25)
                    }
                }
                Gap(32)
            }
            Primary(
                when (step) {
                    0 -> "Begin"
                    6 -> "Open Today"
                    else -> "Continue"
                }
            ) { if (step == 6)vm.set("ready") else step++ }
            if (step < 6) Link(if (step == 0)"Explore without setup" else "Skip setup") { vm.set("ready") }
        }
    }
}
fun preferred(s: State) = s.book.chapters.firstOrNull { it.topic in s.value("interests").split("|") && !s.done(it) } ?: s.book.chapters.firstOrNull { !s.done(it) } ?: s.book.chapters.first()

@Composable fun ThoughtBlock(t: Thought, s: State, vm: Session, go: (String) -> Unit, detail: Boolean = false) {
    val c = s.book.chapter(t)
    val ctx = LocalContext.current
    val saved = s.has("save" + t.id)
    Column(Modifier.clickable(enabled = !detail) { go(t.id) }.padding(vertical = 8.dp)) {
        Text("“" + t.text + "”", fontFamily = serif, fontSize = 31.sp, lineHeight = 41.sp, letterSpacing = (-0.45).sp)
        Gap(18)
        Meta(c.name + "  ·  paraphrase", ink)
        Meta(c.work)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton({ vm.toggle("save" + t.id) }) {
            if (saved) {
                Text("✓", Modifier.semantics { contentDescription = "Remove bookmark" }, color = accent, fontSize = 22.sp)
            } else {
                Icon(painterResource(R.drawable.save), "Save thought", tint = quiet)
            }
        }
        IconButton({ ctx.share(t.text + "\n" + c.name + " · paraphrase · " + c.work) }) { Icon(painterResource(R.drawable.share), "Share thought", tint = quiet) }
        Link("Reflect") { go("new:" + t.text + "\n" + c.name + " · paraphrase\n\n" + t.question) }
        Spacer(Modifier.weight(1f))
        if (!detail) Link("Meaning →") { go(t.id) } else Link("Profile →") { go(c.id) }
    }
}
fun android.content.Context.share(text: String) = startActivity(
    Intent.createChooser(
        Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        },
        null
    )
)

@Composable fun Today(s: State, vm: Session, go: (String) -> Unit) {
    val date = s.now.toLocalDate()
    val t = s.today
    val c = s.book.chapter(t)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Brand()
        Spacer(Modifier.weight(1f))
        IconButton({ go("Settings") }) { Icon(painterResource(R.drawable.settings), "Settings") }
    }
    Gap(24)
    Meta(date.format(DateTimeFormatter.ofPattern("EEEE, MMMM d")), accent)
    val greeting = when (s.now.hour) {
        in 0..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        else -> "Good evening"
    }
    Gap(4)
    Text(greeting + s.value("name").let { if (it.isBlank()) "." else ", $it." }, fontFamily = serif, fontSize = 22.sp)
    Gap(32)
    ThoughtBlock(t, s, vm, go)
    Section("Today’s question")
    val pool = s.book.pool
    val q = pool[(pool.indexOf(t) + s.value("offset$date", "0").toInt()) % pool.size]
    Prose(q.question, 23, 31)
    Link("Write a reflection →") { go("new:" + q.question) }
    Row {
        Link(if (s.has("saveq-" + q.id)) "Saved ✓" else "Save for later") { vm.toggle("saveq-" + q.id) }
        Link("Another question") { vm.set("offset$date", ((s.value("offset$date", "0").toInt() + 1) % pool.size).toString()) }
    }
    val next = s.resume()
    Section(if (next != null)"Continue reading" else "A place to begin")
    LessonRow(next?.c ?: preferred(s), s, go)
    Section("A small practice")
    Prose(c.practice)
    Link(if (s.has("practice$date")) "Practiced ✓" else "Mark as practiced") { vm.toggle("practice$date") }
    Item("Reflect on the practice") { go("new:" + c.practice) }
    Item(if (s.has("savepractice-" + c.id))"Saved practice ✓" else "Save practice") { vm.toggle("savepractice-" + c.id) }
    Section("Discover")
    c.terms.forEach { Item(it.word, it.meaning) { go("term-" + it.word) } }
    if (s.now.hour >= 17) Item("Evening reflection") { go("new:" + s.book.templates.getValue("Evening reflection")) }
}
