package site.hellodeepak.telos

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.*

fun Context.printThought(t: Thought, c: Chapter, paper: String, height: Int, center: Boolean, classic: Boolean): Bitmap {
    val palette = palettes.getValue(paper).map { Color.parseColor("#" + it) }
    val bitmap = Bitmap.createBitmap(1080, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(palette[0])
    fun layout(text: String, size: Int, font: Int, color: Int): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size.toFloat()
            typeface = resources.getFont(font)
            this.color = color
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, 864)
            .setAlignment(if (center) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.14f).setIncludePad(false).build()
    }
    val credit = layout(c.name + " · paraphrase\n" + c.work, 31, R.font.inter, palette[2])
    val text = (82 downTo 30 step 2).firstNotNullOf { size ->
        layout("“" + t.text + "”", size, if (classic)R.font.sourceserif4 else R.font.inter, palette[1]).takeIf { it.height + credit.height + 280 < height }
    }
    canvas.translate(108f, (height - text.height - credit.height - 64) / 2f)
    text.draw(canvas)
    canvas.translate(0f, text.height + 64f)
    credit.draw(canvas)
    return bitmap
}

@Composable fun PrintPage(e: Entry) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var paper by rememberSaveable { mutableStateOf("Ivory") }
    var format by rememberSaveable { mutableStateOf("Square") }
    var center by rememberSaveable { mutableStateOf(false) }
    var classic by rememberSaveable { mutableStateOf(true) }
    var status by remember { mutableStateOf("") }
    val height = when (format) {
        "Square" -> 1080
        "Portrait" -> 1350
        else -> 1920
    }
    val preview by produceState<Bitmap?>(null, paper, height, center, classic) {
        value = null
        value = withContext(Dispatchers.Default) { ctx.printThought(requireNotNull(e.thought), e.c, paper, height, center, classic) }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val bitmap = preview
        if (uri != null && bitmap != null) {
            scope.launch {
                status = withContext(Dispatchers.IO) {
                    runCatching {
                        requireNotNull(ctx.contentResolver.openOutputStream(uri)).use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                        "Image saved."
                    }.getOrDefault("Could not save the image.")
                }
            }
        }
    }
    Title("Share a thought")
    preview?.let { bitmap ->
        Image(bitmap.asImageBitmap(), e.title + " · " + e.c.name + " · paraphrase", Modifier.fillMaxWidth().heightIn(max = 340.dp))
        Row {
            Link("Save PNG") { save.launch("Telos-" + e.id + ".png") }
            Link("Share image") {
                scope.launch {
                    runCatching {
                        val uri = withContext(Dispatchers.IO) {
                            val dir = File(ctx.cacheDir, "prints").apply { mkdirs() }
                            val file = File(dir, e.id + ".png")
                            file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                            FileProvider.getUriForFile(ctx, ctx.packageName + ".prints", file)
                        }
                        ctx.startActivity(
                            Intent.createChooser(
                                Intent(Intent.ACTION_SEND).apply {
                                    type = "image/png"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                },
                                null
                            )
                        )
                    }.onFailure { status = "Could not prepare the image." }
                }
            }
        }
    }
    Meta(status)
    Choices(listOf("Square", "Portrait", "Story"), format) { format = it }
    Choices(palettes.keys.toList(), paper) { paper = it }
    SwitchRow("Centered", center) { center = it }
    SwitchRow("Serif", classic) { classic = it }
}
