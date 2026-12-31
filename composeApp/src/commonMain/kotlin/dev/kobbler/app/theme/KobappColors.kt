package dev.kobbler.app.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class KobappColors(
    val bg: Color,
    val elev1: Color,
    val elev2: Color,
    val elev3: Color,
    val line: Color,
    val lineSoft: Color,

    val textHi: Color,
    val textMd: Color,
    val textLo: Color,
    val textXlo: Color,

    val accHome: Color,
    val accMovies: Color,
    val accTv: Color,
    val accSports: Color,
    val accBooks: Color,
    val accAudio: Color,
    val accLive: Color,
    val accIptv: Color,
    val accWanted: Color,
    val accDown: Color,
    val accNotif: Color,
    val accCal: Color,
    val accSet: Color,

    val action: Color,
    val onAction: Color,

    val ok: Color,
    val warn: Color,
    val err: Color,
)

// The same palette as kobbler's web page (koblibs src/styles/tokens.css, dark).
val KobappColorsDefault = KobappColors(
    bg = Color(0xFF24211B),
    elev1 = Color(0xFF2E2A23),
    elev2 = Color(0xFF38332B),
    elev3 = Color(0xFF443E34),
    line = Color(0xFF50493E),
    lineSoft = Color(0xFF3B362C),

    textHi = Color(0xFFF7F4ED),
    textMd = Color(0xFFC2BAAE),
    // TextContrastTest holds these to a floor: the surfaces are so close together that a dimmer
    // tier reads as absent, not as subtle.
    textLo = Color(0xFFA49C90),
    textXlo = Color(0xFF91887C),

    accHome = Color(0xFFF0C66A),
    accMovies = Color(0xFFE8745A),
    accTv = Color(0xFF6DC3D6),
    accSports = Color(0xFF5FCF8A),
    accBooks = Color(0xFFD9B985),
    accAudio = Color(0xFFD977C5),
    accLive = Color(0xFFEE7D4F),
    accIptv = Color(0xFF7FA8B8),
    accWanted = Color(0xFFA98CE5),
    accDown = Color(0xFF5FD5CF),
    accNotif = Color(0xFFDCD070),
    accCal = Color(0xFF82A4E8),
    accSet = Color(0xFFB1ACA5),

    // One colour for the button a page exists for, whatever the section: the section hues
    // are tuned as hints, and filled across a pill the cool ones clashed with the warm surfaces.
    action = Color(0xFFF0BE55),
    onAction = Color(0xFF241D0A),

    ok = Color(0xFF6BD694),
    warn = Color(0xFFE8C76C),
    err = Color(0xFFEA7460),
)

val LocalKobappColors = staticCompositionLocalOf { KobappColorsDefault }
