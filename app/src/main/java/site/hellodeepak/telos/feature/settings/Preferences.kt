// Compose uses PascalCase and the shared Telos package across feature directories.
@file:Suppress("InvalidPackageDeclaration")

package site.hellodeepak.telos

import androidx.room.withTransaction
import java.time.LocalTime

internal data class Option(
    val id: String,
    val label: String,
    val values: List<String> = emptyList(),
    val initial: String = "",
    val hint: String = ""
) {
    val clock get() = ':' in initial
    val flag get() = !clock && values.isEmpty()
    fun accepts(value: String) = when {
        clock -> runCatching {
            LocalTime.parse(value).toString() == value &&
                value.length == "00:00".length
        }.getOrDefault(false)
        flag -> value == "yes"
        else -> value in values
    }
}

private fun pick(
    id: String,
    label: String,
    choices: String,
    initial: String = choices.substringBefore('|'),
    hint: String = ""
) = Option(id, label, choices.split('|'), initial, hint)
private fun time(id: String, label: String, at: String) = Option(id, label, initial = at)
private fun flag(id: String, label: String, hint: String = "") = Option(id, label, hint = hint)

internal data class Panel(
    val id: String,
    val title: String,
    val keywords: String,
    val keys: String = "",
    val options: List<Option> = emptyList()
) {
    val resetKeys = options.map { it.id } + keys.split(" ").filter(String::isNotBlank)
    fun matches(text: String) = text.normal().let { query ->
        query in (title + keywords + options.joinToString { it.label + it.hint + it.values.joinToString() }).normal()
    }
}

internal val topics = listOf(
    "Greeting", "Thought", "Question", "Reading", "Practice", "Discover",
    "Morning", "Evening", "Challenge"
)
internal fun String.ordered(defaults: List<String>) = (split("|").filter { it in defaults } + defaults).distinct()
internal val alertTypes = linkedMapOf(
    "reminder" to "Morning wisdom",
    "eveningAlert" to "Evening reflection",
    "practiceAlert" to "Daily practice",
    "readingAlert" to "Reading reminder",
    "writingAlert" to "Journal reminder",
    "learnAlert" to "Learning reminder"
)
internal val weekdays = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
private const val ACCENTS = "Terracotta|Sage|Ocean|Plum|Amber"
private const val LEVELS = "Off|Low|Medium|High"

internal val panels = listOf(
    Panel(
        "profile",
        "Personalization",
        "display name interests experience daily intention favorite philosophers schools goals routine repeat " +
            "onboarding",
        "name interests experience intent routine schools favorites",
        listOf(
            pick("startup", "Startup screen", "Today|Explore|Learn|Journal|Library"),
            flag("generic", "Use general recommendations", "Ignore profile choices when suggesting a lesson.")
        )
    ),
    Panel(
        "appearance",
        "Appearance",
        "theme schedule preview OLED ivory charcoal system",
        options = listOf(
            pick("accent", "Accent color", ACCENTS),
            pick("tone", "Paper tone", "Original|Warm|Cool|Neutral"),
            pick("typeface", "Typography", "Classic|Sans serif|Serif"),
            pick("globalSize", "Text scale (%)", "90|100|110|120|135", "100"),
            pick("density", "Interface density", "Compact|Comfortable|Spacious", "Comfortable"),
            pick("radius", "Corner radius", "Square|Soft|Round", "Soft"),
            pick("iconStyle", "Icon style", "Outline|Framed"),
            flag("schedule", "Scheduled theme", "Switch between ivory and a dark theme each day."),
            time("dawn", "Light from", "07:00"), time("dusk", "Dark from", "19:00"),
            pick("nightTheme", "Night theme", "Charcoal|OLED")
        )
    ),
    Panel(
        "nav",
        "Navigation & motion",
        "tabs order rearrange preview bottom floating island",
        "tabOrder",
        listOf(
            pick("barStyle", "Bar style", "Clear Liquid Glass|Frosted Glass|Solid|Minimal"),
            pick("opacity", "Bar opacity (%)", "65|80|90|100", "100", "Lower values reveal more of the page."),
            pick("barHeight", "Bar height", "54|62|70|78", "62"),
            pick("barWidth", "Bar width (%)", "85|92|100", "100"),
            pick("barGap", "Bottom spacing", "6|10|15|22|30", "15"),
            pick("bubble", "Selection bubble (%)", "90|95|100|105|110", "100"),
            pick("shine", "Glass reflections", LEVELS, "Medium"),
            pick("bend", "Refraction", LEVELS, "Medium"),
            pick("shadow", "Shadow", LEVELS, "Medium"),
            pick("selected", "Selected icon color", "Automatic|" + ACCENTS),
            pick("iconSize", "Icon size", "19|21|23|25|27", "23"),
            pick("labelSize", "Label size", "Small|Regular|Large", "Regular"),
            flag("noLabels", "Hide tab labels"), flag("noDrag", "Disable drag to switch"),
            flag("autoHide", "Hide while scrolling", "Scroll up to reveal the bar."),
            pick("speed", "Animation speed", "Slow|Normal|Fast", "Normal"),
            pick("bounce", "Spring bounce", LEVELS, "Medium"),
            pick("haptic", "Tab haptics", LEVELS),
            flag("still", "Reduce motion")
        )
    ),
    Panel(
        "daily",
        "Today & daily wisdom",
        "sections show hide order greeting morning evening challenge discover practice question thought quotes " +
            "philosophers traditions favorites",
        "sections hidden",
        listOf(
            time("refresh", "Daily refresh", "00:00"),
            pick(
                "dailyPool",
                "Daily thought selection",
                "All|Favorites|Schools|Interests|Saved",
                hint = "Uses your profile and falls back to the full collection when empty."
            ),
            pick("passage", "Passage length", "Any|Short|Long"),
            flag("avoid", "Avoid recent thoughts", "Prefer thoughts not shown during the past week."),
            pick("goal", "Daily reading goal (minutes)", "Off|2|5|10|15|20|30")
        )
    ),
    Panel(
        "reader",
        "Reading",
        "preview focus mode volume keys text size font line spacing book pages progress",
        options = listOf(
            flag("sans", "Sans serif reading font"),
            pick("size", "Font size (sp)", "16|18|19|21|24|28", "19"),
            pick("weight", "Font weight", "Regular|Medium|Bold"),
            pick("leading", "Extra line spacing", "8|10|12|16", "12"),
            pick("tracking", "Letter spacing", "Normal|Wide|Wider"),
            pick("paragraph", "Paragraph spacing", "8|14|20|28", "14"),
            pick("margins", "Page margins", "12|22|30|38", "22"),
            pick("align", "Text alignment", "Start|Justified|Center"),
            flag("noIndent", "Disable paragraph indents"), flag("noHyphen", "Disable hyphenation"),
            pick("readerTheme", "Reading background", "App|Ivory|Sepia|Charcoal|OLED"),
            pick("brightness", "Reading brightness (%)", "System|15|30|50|70|100"),
            flag("awake", "Keep screen awake"), flag("noProgress", "Hide reading progress"),
            flag("noHeadings", "Hide chapter headings"), flag("fullReader", "Full screen"),
            flag("readerFocus", "Open in focus mode"), flag("volumeKeys", "Volume buttons turn pages"),
            pick("paging", "Reading mode", "Continuous|Paginated"),
            flag("restart", "Start at the beginning", "Ignore saved positions when reopening a reading."),
            flag("estimate", "Show reading time")
        )
    ),
    Panel(
        "learning",
        "Learning",
        "completed courses reset lesson progress goals targets quiz",
        options = listOf(
            pick("target", "Daily learning target", "Off|1|2|3|5"),
            pick("lessonLength", "Preferred lesson length", "Any|Under 10 min|10–20 min|Over 20 min"),
            pick("difficulty", "Preferred difficulty", "Automatic|Introductory|Intermediate|Advanced"),
            flag("suggest", "Suggest a course reading"),
            pick("review", "Recall frequency", "Off|Every day|Every 3 days|Weekly"),
            pick("spacing", "Spaced repetition", "Off|1 day|3 days|7 days"),
            pick("quiz", "Cards per round", "3|5|10|15", "10"),
            flag("noStats", "Hide learning statistics"), flag("streaks", "Show reading streak"),
            flag("noTrack", "Pause progress tracking"), flag("noResume", "Hide unfinished lessons")
        )
    ),
    Panel(
        "journal",
        "Journal & reflection",
        "archive trash backup encrypted private entry protection writing reminders tags",
        "template defaultTags",
        listOf(
            pick("writingFont", "Writing font", "Serif|Sans serif|Monospace"),
            pick("writingSize", "Writing size", "16|18|20|24|28", "18"),
            pick(
                "autosave",
                "Automatic saving",
                "Immediate|2 seconds|5 seconds|15 seconds|Manual",
                hint = "Manual drafts stay in memory until you save. Save before closing Telos."
            ),
            pick("dates", "Date format", "ISO|Day first|Month first"),
            pick("times", "Time format", "Off|12 hour|24 hour"),
            flag("mood", "Mood tracking"), flag("writeFocus", "Open editor in focus mode"),
            pick("journalTheme", "Journal appearance", "App|Ivory|Sepia|Charcoal|OLED"),
            pick(
                "retention",
                "Delete from Trash after",
                "Never|7 days|30 days|90 days",
                hint = "Expired entries are erased permanently on the next cleanup."
            )
        )
    ),
    Panel(
        "alerts",
        "Notifications & reminders",
        "morning wisdom evening reflection daily practice reading learning journal writing custom schedules " +
            "weekdays test notification",
        alertTypes.keys.joinToString(" ") + " weekdays alertsEnabled muteAlerts",
        listOf(
            flag("quietHours", "Quiet hours"),
            time("quietFrom", "Quiet from", "22:00"),
            time("quietTo", "Quiet until", "07:00"),
            flag("vibrate", "Vibration"),
            flag("silent", "Disable sound"),
            flag("privateAlert", "Private notification previews")
        )
    ),
    Panel(
        "widgets",
        "Home screen widgets",
        "pin add customize preview sizes theme transparency font typography alignment corners radius " +
            "glass clock seconds opacity attribution tap refresh content schedule reset"
    ),
    Panel(
        "storage",
        "Books & storage",
        "downloads offline location cache temporary files history bookmarks highlights collections",
        "externalBooks",
        options = listOf(
            flag("wifi", "Wi-Fi only downloads"),
            flag(
                "autoBook",
                "Download newly saved books",
                "Saving an online edition contacts gutenberg.pglaf.org."
            )
        )
    ),
    Panel(
        "privacy",
        "Privacy & security",
        "biometrics device unlock lock screenshots private notifications permissions dashboard history journal",
        "lock screenshots privateAlert",
        listOf(
            pick("lockDelay", "Lock after leaving Telos", "Immediately|1 minute|5 minutes|15 minutes"),
            flag("hideRecents", "Hide recent previews"),
            flag("noHistory", "Disable reading history"),
            flag("recentQueries", "Remember Explore searches", "Only searches used to open a result are saved.")
        )
    ),
    Panel(
        "backup",
        "Backup & data",
        "encrypted passphrase create restore import export preferences scheduled local history selective reset " +
            "delete all"
    ),
    Panel(
        "access",
        "Accessibility",
        "screen reader talkback reduce motion text size scale",
        "still globalSize",
        options = listOf(
            flag("contrast", "High contrast"),
            flag("bigTargets", "Larger touch targets"),
            flag("bold", "Bold text"),
            flag("opaque", "Reduce transparency"),
            flag("assist", "Reading assistance", "Increase line and letter spacing and use left-aligned text."),
            pick("scale", "Interface scale (%)", "100|105|110|120"),
            flag("vision", "Blue and orange palette"),
            flag("noDecor", "Disable decorative animations")
        )
    ),
    Panel(
        "updates",
        "App updates",
        "automatic updates auto-update check for updates install version GitHub downloads",
        UPDATE_KEYS
    ),
    Panel(
        "about",
        "About Telos",
        "version build share updates website github issue feature feedback privacy policy licenses sources " +
            "attribution credits"
    )
)

internal val options = panels.flatMap { it.options }.associateBy { it.id }
