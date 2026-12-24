package dev.kobbler.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.PlaybackSubtitleTrackDto
import dev.kobbler.app.data.SubtitleSearchResultDto
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.navigation.InterceptBack
import dev.kobbler.kobfocus.FocusScopeHost
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.rememberFocusScopeStore
import dev.kobbler.kobplayer.ui.MenuToggle
import dev.kobbler.kobplayer.ui.PillButton
import dev.kobbler.kobplayer.ui.ToggleRow
import dev.kobbler.kobplayer.ui.press
import dev.kobbler.kobplayer.ui.rememberLit
import dev.kobbler.kobplayer.ui.rowSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Languages = listOf(
    "eng" to "English",
    "spa" to "Spanish",
    "fre" to "French",
    "ger" to "German",
    "ita" to "Italian",
    "por" to "Portuguese",
    "jpn" to "Japanese",
    "kor" to "Korean",
    "chi" to "Chinese",
    "ara" to "Arabic",
    "dut" to "Dutch",
    "pol" to "Polish",
    "tur" to "Turkish",
    "swe" to "Swedish",
    "nor" to "Norwegian",
    "dan" to "Danish",
    "fin" to "Finnish",
    "rus" to "Russian",
)

private const val LanguagesShown = 6
private const val SearchSettleMs = 400L

/** Subtitles from the providers, for the title that is playing. A language or two, then a list that adds with one press. */
@Composable
fun SubtitleSearchOverlay(
    api: KobblerApi,
    mediaType: String,
    mediaId: String,
    sessionId: String,
    onDismiss: () -> Unit,
    onSubtitleAdded: (PlaybackSubtitleTrackDto) -> Unit,
) {
    val formFactor = LocalFormFactor.current
    val scope = rememberCoroutineScope()
    var languages by remember { mutableStateOf(listOf("eng")) }
    var forcedOnly by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<List<SubtitleSearchResultDto>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf<String?>(null) }
    var added by remember { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(languages) {
        found = null
        failed = false
        delay(SearchSettleMs)
        try {
            found = when {
                languages.isEmpty() -> emptyList()
                mediaType == "movie" -> api.searchMovieSubtitles(mediaId, languages)
                else -> api.searchEpisodeSubtitles(mediaId, languages)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
            found = emptyList()
        }
    }
    fun add(result: SubtitleSearchResultDto) {
        if (adding != null || result.key in added) return
        adding = result.key
        failed = false
        scope.launch {
            try {
                onSubtitleAdded(api.downloadSubtitleToSession(sessionId = sessionId, provider = result.provider, subtitleId = result.id, language = result.language))
                added = added + result.key
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            } finally {
                adding = null
            }
        }
    }
    InterceptBack(enabled = true, onBack = onDismiss)

    // The overlay sits outside the navigation focus host, so it hosts its own scope:
    // without one nothing claims entry focus and the D-pad has nowhere to land.
    FocusScopeHost(id = "subtitle-search", store = rememberFocusScopeStore()) {
        BoxWithConstraints(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)) {
            val width = if (formFactor == FormFactor.Phone) (maxWidth * 0.4f).coerceIn(290.dp, 380.dp) + sidePanelFade(formFactor) else sidePanelWidth(formFactor, maxWidth)
            SidePanel("subsearch", formFactor, width, onDismiss) {
                // Opened from the head of a menu, so its way out is up there too.
                PanelTitleRow("Find subtitles") { if (formFactor != FormFactor.TV) PanelClose("Close subtitle search", onDismiss) }
                val shown = found?.filter { !forcedOnly || it.isForced }
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), modifier = Modifier.fillMaxWidth().weight(1f)) {
                    item("languages") {
                        PanelLabel("Languages")
                        LanguageChoices(languages) { code -> languages = if (code in languages) languages - code else languages + code }
                    }
                    item("forced") {
                        ToggleRow("Forced only", "Just the lines in another language", MenuToggle(forcedOnly) { forcedOnly = it }, playerColors(), Modifier.focusKey("forced"))
                    }
                    item("results") { PanelLabel("Results") }
                    if (failed) item("failed") { Text("That didn't work. Try again.", style = KobappTheme.type.bodySm, color = KobappTheme.colors.err, modifier = Modifier.padding(10.dp)) }
                    when {
                        shown == null -> item("loading") {
                            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp), color = KobappTheme.colors.textMd, strokeWidth = 2.dp) }
                        }
                        shown.isEmpty() && !failed -> item("none") { Text("No subtitles found", style = KobappTheme.type.bodySm, color = KobappTheme.colors.textLo, modifier = Modifier.padding(10.dp)) }
                        else -> items(shown, key = { it.key }) { ResultRow(it, adding = adding == it.key, added = it.key in added) { add(it) } }
                    }
                }
            }
        }
    }
}

private val SubtitleSearchResultDto.key get() = "$provider-$id"

@Composable
private fun LanguageChoices(chosen: List<String>, onToggle: (String) -> Unit) {
    val colors = playerColors()
    val size = rowSize(LocalFormFactor.current.playerChrome())
    val phone = LocalFormFactor.current == FormFactor.Phone
    var all by remember { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Languages.take(if (all) Languages.size else LanguagesShown).forEachIndexed { index, (code, name) ->
            val on = code in chosen
            PillButton(
                name, { onToggle(code) }, colors, size,
                Modifier.focusKey("lang.$code", preferredEntry = index == 0).semantics { selected = on },
                // White is where a remote stands, so there a choice is ticked instead.
                icon = Icons.Outlined.Check.takeIf { on && !phone }, chosen = on && phone, described = false,
            )
        }
        if (!all) PillButton("More", { all = true }, colors, size, Modifier.focusKey("lang.more"), described = false)
    }
}

@Composable
private fun ResultRow(result: SubtitleSearchResultDto, adding: Boolean, added: Boolean, onAdd: () -> Unit) {
    val colors = playerColors()
    val lit = rememberLit()
    val content = if (lit.focused) colors.onPrimary else colors.primary
    Row(
        Modifier.focusKey("result.${result.key}").fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(10.dp))
            .background(if (lit.focused) colors.primary else if (lit.hovered) colors.soft else Color.Transparent)
            .press(lit, onClick = onAdd)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            val kind = listOfNotNull("forced".takeIf { result.isForced }, "sound described".takeIf { result.isHearingImpaired })
            val language = Languages.firstOrNull { it.first == result.language }?.second ?: result.language.uppercase()
            Text((listOf(language) + kind).joinToString(", "), style = KobappTheme.type.body, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val facts = listOfNotNull(result.format?.uppercase(), result.provider, result.downloadCount?.takeIf { it > 0 }?.let { "$it downloads" })
            Text(facts.joinToString(", "), style = KobappTheme.type.caption, color = content.copy(alpha = 0.66f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            if (adding) "Adding…" else if (added) "Added" else "Add",
            style = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold), color = if (lit.focused) content else if (added) KobappTheme.colors.ok else colors.accent,
        )
    }
}
