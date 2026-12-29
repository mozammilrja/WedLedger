package com.wedledger.core.designsystem

import android.content.res.Resources
import android.graphics.Typeface
import android.graphics.fonts.Font
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wedledger.core.model.Lang

/** The colours of the design system (docs/design, wedledger_design_system.md), by meaning. */
@Immutable
data class WlColors(
    val dark: Boolean,
    val accent: Color,
    val primary: Color,
    val onPrimary: Color,
    val surface: Color,
    val card: Color,
    val low: Color,
    val tone: Color,
    val high: Color,
    val text: Color,
    val soft: Color,
    val outline: Color,
    val hairline: Color,
    val inverse: Color,
    val onInverse: Color,
    /** Text colours for amounts and states. */
    val good: Color,
    val warn: Color,
    val bad: Color,
    val info: Color,
    val goodBox: Color,
    val onGoodBox: Color,
    val warnBox: Color,
    val onWarnBox: Color,
    val badBox: Color,
    val onBadBox: Color,
    val infoBox: Color,
    val onInfoBox: Color,
)

private val Light =
    WlColors(
        false,
        Color(0xFFD71921),
        Color(0xFFAE0012),
        Color.White,
        Color(0xFFF7F7F8),
        Color.White,
        Color(0xFFF1F1F3),
        Color(0xFFEAEAEF),
        Color(0xFFE2E2E7),
        Color(0xFF141416),
        Color(0xFF52525B),
        Color(0xFF71717A),
        Color(0xFFD4D4D8),
        Color(0xFF141416),
        Color(0xFFF4F4F5),
        good = Color(0xFF137333),
        warn = Color(0xFF9A5B00),
        bad = Color(0xFFAE0012),
        info = Color(0xFF00598D),
        Color(0xFFE6F4EA),
        Color(0xFF0D5224),
        Color(0xFFFEF3D6),
        Color(0xFF5C3600),
        Color(0xFFFFDAD6),
        Color(0xFF410002),
        Color(0xFFE8F2FF),
        Color(0xFF003354),
    )
/**
 * The design gives green and amber text only for light surfaces. On dark ones they would be too dark to read (below 4.5
 * : 1), so they are lighter here.
 */
private val Dark =
    WlColors(
        true,
        Color(0xFFD71921),
        Color(0xFFFF544C),
        Color(0xFF2B0002),
        Color(0xFF121214),
        Color(0xFF18181B),
        Color(0xFF18181B),
        Color(0xFF1F1F23),
        Color(0xFF27272C),
        Color(0xFFF4F4F5),
        Color(0xFFA1A1AA),
        Color(0xFF71717A),
        Color(0xFF2E2E34),
        Color(0xFFF4F4F5),
        Color(0xFF18181B),
        good = Color(0xFF6BCB8B),
        warn = Color(0xFFF0B455),
        bad = Color(0xFFFF7B73),
        info = Color(0xFF97CBFF),
        Color(0xFFE6F4EA),
        Color(0xFF0D5224),
        Color(0xFFFEF3D6),
        Color(0xFF5C3600),
        Color(0xFF93000A),
        Color(0xFFFFDAD6),
        Color(0xFF004A77),
        Color(0xFFE8F2FF),
    )

fun wlColors(dark: Boolean) = if (dark) Dark else Light

/** Sizes, weights and spacing exactly as in the design's tokens. */
@Immutable
class WlType internal constructor(f: Faces) {
    private fun style(face: FontFamily, size: Int, line: Int, spacing: Double, tabular: Boolean = false) =
        TextStyle(
            fontFamily = face,
            fontSize = size.sp,
            lineHeight = line.sp,
            letterSpacing = spacing.sp,
            fontFeatureSettings = if (tabular) "tnum" else null,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        )

    val display = style(f.wix700, 40, 46, -0.5)
    val displayM = style(f.wix700, 28, 34, -0.25)
    val headlineL = style(f.wix600, 28, 34, -0.25)
    val headline = style(f.wix600, 22, 28, -0.15)
    val titleL = style(f.sans600, 18, 24, 0.0, true)
    val title = style(f.sans600, 16, 22, 0.0, true)
    val bodyL = style(f.sans400, 15, 22, 0.0, true)
    val body = style(f.sans400, 14, 20, 0.0, true)
    val labelL = style(f.sans600, 14, 18, 0.1, true)
    val label = style(f.sans500, 12, 16, 0.2, true)
    val tab = style(f.sans500, 12, 14, 0.4)
    val caps = style(f.mono500, 12, 14, 0.4)
    val capsWide = style(f.mono500, 12, 14, 0.8)
    val mono = style(f.mono600, 14, 20, 0.0)
    val key = style(f.wix600, 22, 28, 0.0)
}

/** The same fonts for drawing outside of Compose, such as the pages of a report. */
class WlFonts(context: android.content.Context) {
    private val f = Faces.of(context.resources)
    val plain: Typeface = f.typeface(R.font.instrument_sans, 400)
    val strong: Typeface = f.typeface(R.font.instrument_sans, 600)
}

/**
 * The bundled fonts with a fixed order of fallbacks: Instrument Sans has no ₹ and none of the Latin fonts has
 * Devanagari. Without this, both would come from whatever the phone's maker installed, and look different on every
 * phone.
 */
internal class Faces(private val r: Resources) {
    private fun font(id: Int, weight: Int) =
        android.graphics.fonts.FontFamily.Builder(
                Font.Builder(r, id).setWeight(weight).setFontVariationSettings("'wght' $weight").build()
            )
            .build()

    private fun plain(id: Int) = android.graphics.fonts.FontFamily.Builder(Font.Builder(r, id).build()).build()

    private fun face(id: Int, weight: Int): FontFamily = FontFamily(typeface(id, weight))

    fun typeface(id: Int, weight: Int): Typeface =
        Typeface.CustomFallbackBuilder(font(id, weight))
            .setStyle(android.graphics.fonts.FontStyle(weight, android.graphics.fonts.FontStyle.FONT_SLANT_UPRIGHT))
            .apply { if (id == R.font.instrument_sans) addCustomFallback(font(R.font.wix_madefor_display, weight)) }
            .addCustomFallback(font(R.font.noto_sans_devanagari, weight))
            .setSystemFallback("sans-serif")
            .build()

    val wix700 = face(R.font.wix_madefor_display, 700)
    val wix600 = face(R.font.wix_madefor_display, 600)
    val sans400 = face(R.font.instrument_sans, 400)
    val sans500 = face(R.font.instrument_sans, 500)
    val sans600 = face(R.font.instrument_sans, 600)
    val mono500 = face(R.font.source_code_pro, 500)
    val mono600 = face(R.font.source_code_pro, 600)
    val icons = FontFamily(Typeface.CustomFallbackBuilder(plain(R.font.symbols_outlined)).build())
    val iconsFilled = FontFamily(Typeface.CustomFallbackBuilder(plain(R.font.symbols_filled)).build())

    companion object {
        @Volatile private var made: Faces? = null

        /** Loading the fonts takes a few milliseconds and is done once. */
        fun of(r: Resources): Faces = made ?: synchronized(this) { made ?: Faces(r).also { made = it } }
    }
}

private val LocalColors = staticCompositionLocalOf { Light }
private val LocalType = staticCompositionLocalOf<WlType> { error("WedLedgerTheme is missing") }
internal val LocalFaces = staticCompositionLocalOf<Faces> { error("WedLedgerTheme is missing") }
val LocalLang = staticCompositionLocalOf { Lang.EN }

/** How amounts are drawn: as dots while somebody else looks at the phone, or always with their paise. */
class Amounts(val hidden: Boolean = false, val paise: Boolean = false)

val LocalAmounts = staticCompositionLocalOf { Amounts() }
private val AMOUNT = Regex("""₹\s?[0-9][0-9,]*(\.[0-9]+)?""")

/**
 * Works on the finished text, in the one place where all text is drawn: no screen can forget it. What is copied, shared
 * or printed stays as it is.
 */
fun Amounts.of(text: String): String =
    if ('₹' !in text || (!hidden && !paise)) text
    else
        AMOUNT.replace(text) {
            if (hidden) "₹••••" else if (it.groupValues[1].isEmpty()) it.value + ".00" else it.value
        }

/** Fields on a white card are grey, fields on the grey page are white. */
val LocalOnCard = androidx.compose.runtime.compositionLocalOf { false }

/** Shortcuts: `Wl.color.good`, `Wl.type.mono`. */
object Wl {
    val color: WlColors
        @Composable @ReadOnlyComposable get() = LocalColors.current

    val type: WlType
        @Composable @ReadOnlyComposable get() = LocalType.current

    val lang: Lang
        @Composable @ReadOnlyComposable get() = LocalLang.current
}

object Radius {
    val small = RoundedCornerShape(10.dp)
    val field = RoundedCornerShape(12.dp)
    val tile = RoundedCornerShape(16.dp)
    val card = RoundedCornerShape(20.dp)
    val pill = RoundedCornerShape(50)
}

@Composable
fun WedLedgerTheme(dark: Boolean, lang: Lang, content: @Composable () -> Unit) {
    val res = LocalContext.current.applicationContext.resources
    val faces = remember { Faces.of(res) }
    val type = remember(faces) { WlType(faces) }
    val c = wlColors(dark)
    MaterialTheme(
        colorScheme = remember(dark) { c.material() },
        shapes = Shapes(Radius.small, Radius.field, Radius.tile, Radius.card, Radius.card),
        typography = remember(type) { type.material() },
    ) {
        CompositionLocalProvider(
            LocalColors provides c,
            LocalType provides type,
            LocalFaces provides faces,
            LocalLang provides lang,
            content = content,
        )
    }
}

/** The same colours for the few Material components in use (date picker, dialogs, switches). */
private fun WlColors.material(): ColorScheme =
    (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = badBox,
        onPrimaryContainer = onBadBox,
        inversePrimary = if (dark) Color(0xFFAE0012) else Color(0xFFFFB4AC),
        secondary = text,
        onSecondary = surface,
        secondaryContainer = high,
        onSecondaryContainer = text,
        tertiary = info,
        onTertiary = surface,
        tertiaryContainer = infoBox,
        onTertiaryContainer = onInfoBox,
        background = surface,
        onBackground = text,
        surface = surface,
        onSurface = text,
        surfaceVariant = tone,
        onSurfaceVariant = soft,
        surfaceTint = Color.Transparent,
        inverseSurface = inverse,
        inverseOnSurface = onInverse,
        error = bad,
        onError = if (dark) Color(0xFF690005) else Color.White,
        errorContainer = badBox,
        onErrorContainer = onBadBox,
        outline = outline,
        outlineVariant = hairline,
        surfaceBright = card,
        surfaceDim = tone,
        surfaceContainerLowest = card,
        surfaceContainerLow = low,
        surfaceContainer = tone,
        surfaceContainerHigh = if (dark) tone else card,
        surfaceContainerHighest = high,
    )

private fun WlType.material() =
    Typography(
        display,
        displayM,
        displayM,
        headlineL,
        headlineL,
        headline,
        titleL,
        title,
        labelL,
        bodyL,
        body,
        label,
        labelL,
        label,
        tab,
    )
