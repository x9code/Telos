@file:Suppress("InvalidPackageDeclaration")

package site.hellodeepak.telos

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import androidx.core.graphics.ColorUtils
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val LIGHT_THRESHOLD = 0.18
private const val SECONDARY_WEIGHT = 0.25f

internal val Style.samplesWallpaper get() = adaptive || isGlass
internal val Style.adaptive get() = autoContrast && translucentPaper

internal data class WidgetWallpaper(val primary: Int, val secondary: Int, val supportsDarkText: Boolean)

internal fun Style.accessiblePaper(opaque: Boolean): Style {
    if (!opaque) return this
    return copy(opacity = 100, glassIntensity = 0)
}

internal fun Style.forWallpaper(wallpaper: WidgetWallpaper?): Style {
    if (!adaptive || wallpaper == null) return this
    // Around 0.18 relative luminance, black and white have equal contrast.
    val estimate = ColorUtils.blendARGB(wallpaper.primary, wallpaper.secondary, SECONDARY_WEIGHT)
    val bright = wallpaper.supportsDarkText || ColorUtils.calculateLuminance(estimate) >= LIGHT_THRESHOLD
    return copy(light = !bright)
}

internal fun Context.widgetLayout(style: Style): RemoteViews {
    if (!style.adaptive) return RemoteViews(packageName, R.layout.wisdom)
    val layout = if (style.light) R.layout.wisdom_on_dark else R.layout.wisdom_on_light
    return RemoteViews(packageName, layout).apply {
        // A launcher may know the actual region under this widget better than the global palette.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) setLightBackgroundLayoutId(R.layout.wisdom_on_light)
    }
}

internal fun Context.homeColors(): WidgetWallpaper? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return null
    return runCatching {
        WallpaperManager.getInstance(this).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)?.let { colors ->
            val primary = colors.primaryColor.toArgb()
            val hint = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                colors.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0
            WidgetWallpaper(primary, colors.secondaryColor?.toArgb() ?: primary, hint)
        }
    }.getOrNull()
}

internal suspend fun Context.widgetWallpaper(needed: Boolean): WidgetWallpaper? = withContext(Dispatchers.IO) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        runCatching { WallpaperUpdates.observe(applicationContext, needed) }
    }
    if (needed) homeColors() else null
}

@RequiresApi(Build.VERSION_CODES.O_MR1)
private object WallpaperUpdates {
    private var listener: WallpaperManager.OnColorsChangedListener? = null

    @Synchronized
    fun observe(app: Context, needed: Boolean) {
        if (needed == (listener != null)) return
        val manager = WallpaperManager.getInstance(app)
        if (!needed) {
            listener?.let { manager.removeOnColorsChangedListener(it) }
            listener = null
            return
        }
        val callback = WallpaperManager.OnColorsChangedListener { _, which ->
            if (which and WallpaperManager.FLAG_SYSTEM != 0) {
                // A live wallpaper can emit a burst of palette changes. Read the latest at execution.
                val refresh = OneTimeWorkRequestBuilder<DailyWorker>().setInitialDelay(1, TimeUnit.SECONDS).build()
                WorkManager.getInstance(app).enqueueUniqueWork("widgetPalette", ExistingWorkPolicy.KEEP, refresh)
            }
        }
        manager.addOnColorsChangedListener(callback, Handler(Looper.getMainLooper()))
        listener = callback
    }
}
