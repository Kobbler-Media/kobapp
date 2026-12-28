package dev.kobbler.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.ApiException
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.kobChromeInsets
import dev.kobbler.app.ui.navigation.InterceptBack
import dev.kobbler.kobfocus.LocalFocusScope
import dev.kobbler.kobfocus.focusInert
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup
import dev.kobbler.kobplayer.Player
import dev.kobbler.kobplayer.mapState
import dev.kobbler.kobplayer.ui.KeyHint
import dev.kobbler.kobplayer.ui.PillButton
import dev.kobbler.kobplayer.ui.PlayerChrome
import dev.kobbler.kobplayer.ui.RoundButton
import dev.kobbler.kobplayer.ui.RowSize
import dev.kobbler.kobplayer.ui.rowSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Moves the ends of what is skipped, over the picture they are at. Everyone who watches this file gets the result. */
@Composable
internal fun BoxScope.SkipEditor(player: Player, state: GlobalPlayerState, api: KobblerApi, formFactor: FormFactor, durationMs: Long, cues: List<ThumbnailCue>, onClose: () -> Unit) {
    val target = remember { state.skipTarget(api) } ?: return onClose()
    val scope = rememberCoroutineScope()
    val wasPlaying = remember { player.isPlaying.value }
    val openedAt = remember { state.timeline.toAbsoluteMs(player.currentMs.value) / 1000.0 }
    val drive = remember { EditorPlayer(player, state.timeline, scope) }
    val tv = formFactor == FormFactor.TV
    val editor = remember { SkipEditorState(target, durationMs / 1000.0, openedAt, steps = tv, player = drive) }

    DisposableEffect(Unit) {
        state.editingSkips = true
        player.pause()
        onDispose { state.editingSkips = false }
    }
    LaunchedEffect(Unit) {
        try {
            editor.loaded(target.load())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            state.flashNote("The skip points couldn't be read")
            onClose()
        }
    }
    LaunchedEffect(editor.trying) { if (editor.trying) editor.followTry() }
    LaunchedEffect(editor.message) {
        if (editor.message != null) {
            delay(4_000)
            editor.message = null
        }
    }
    val leave = {
        drive.seek(openedAt)
        if (wasPlaying) player.play()
        onClose()
    }
    val save: () -> Unit = {
        if (!editor.saving) {
            editor.saving = true
            scope.launch {
                try {
                    target.save(editor.saved.orEmpty(), editor.parts)?.let { state.skipSegments = it }
                    state.flashNote("Saved for everyone who watches this")
                    leave()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    editor.saving = false
                    editor.message = (e as? ApiException)?.serverMessage ?: "That couldn't be saved"
                }
            }
        }
    }
    InterceptBack(enabled = true, onBack = leave)

    val colors = playerColors()
    val position = remember(player, state.timeline) { player.currentMs.mapState(state.timeline::toAbsoluteMs) }.collectAsState()
    Column(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .pointerInput(Unit) { detectTapGestures {} }
            .background(Brush.verticalGradient(0f to colors.scrim.copy(alpha = 0f), 0.4f to colors.scrim.copy(alpha = 0.8f), 1f to colors.scrim.copy(alpha = 0.96f)))
            .windowInsetsPadding(kobChromeInsets)
            .padding(horizontal = if (formFactor == FormFactor.Phone) 20.dp else if (tv) 36.dp else 28.dp)
            .padding(top = 60.dp, bottom = if (formFactor == FormFactor.Phone) 10.dp else 24.dp)
            .focusKeyGroup("skipedit"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (editor.saved == null) return@Column
        editor.message?.let { Text(it, style = KobappTheme.type.bodySm, color = colors.primary) }
        if (tv) TvSkipEditor(editor, cues, position, isPlaying = player.isPlaying.collectAsState().value, onSave = save, onLeave = leave)
        else PointedSkipEditor(editor, cues, position, player.isPlaying.collectAsState().value, formFactor, save, leave)
    }
}

/** With a finger or a mouse everything is there at once, and what is pressed most is at the right thumb. */
@Composable
private fun PointedSkipEditor(editor: SkipEditorState, cues: List<ThumbnailCue>, position: State<Long>, isPlaying: Boolean, formFactor: FormFactor, onSave: () -> Unit, onCancel: () -> Unit) {
    val phone = formFactor == FormFactor.Phone
    val colors = playerColors()
    val size = rowSize(formFactor.playerChrome())
    val part = editor.part
    val adding = editor.step == EditStep.Add
    val editing = part != null && !adding
    val saveButton = @Composable { PillButton("Save", onSave, colors, size, Modifier.focusKey("save"), enabled = !editor.saving, fill = colors.accent, described = false) }
    val binButton = @Composable { RoundButton("Remove this part", Icons.Outlined.DeleteOutline, editor::remove, colors, 48.dp, 22.dp, Modifier.focusKey("remove")) }
    BoxWithConstraints {
        val narrow = maxWidth < 720.dp
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!narrow) Text(editorTitle(editor), style = KobappTheme.type.h3, color = colors.primary, maxLines = 1, modifier = Modifier.padding(end = 8.dp))
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                editor.parts.forEachIndexed { i, it ->
                    PillButton(
                        segmentName(it.type), { editor.focus(i, EditStep.Start) }, colors, size, Modifier.focusKey("part.${it.key}"), chosen = i == editor.index && !adding,
                        after = if (phone || editor.parts.size > 3) null else "${exactClock(it.start)} to ${exactClock(it.end)}", described = false,
                    )
                }
                PillButton("Add", editor::toggleAdding, colors, size, Modifier.focusKey("add"), Icons.Outlined.Add, chosen = adding && editor.parts.isNotEmpty(), described = false)
            }
            if (phone && editing) binButton()
            PillButton("Cancel", onCancel, colors, size, Modifier.focusKey("cancel"), described = false)
            if (!phone || !editing) saveButton()
        }
    }
    if (part == null) Text("Nothing to skip yet.", style = KobappTheme.type.body, color = colors.primaryDim)
    if (adding) {
        AddRow(editor, size)
        return
    }
    if (part == null) return
    SkipFilmStrip(editor, cues, position, if (phone) 52.dp else 72.dp, handles = true)
    SkipFileMap(editor)
    BoxWithConstraints {
        val tight = maxWidth < 720.dp
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (tight) 3.dp else 6.dp)) {
            RoundButton(if (isPlaying) "Pause" else "Play", if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, editor::togglePlay, colors, 48.dp, 26.dp, Modifier.focusKey("play"), fill = colors.raised)
            for (edge in PartEdge.entries) EdgeField(editor, part, edge, worded = !tight)
            val less = @Composable { RoundButton("Half a second earlier", Icons.Outlined.Remove, { editor.nudge(-0.5) }, colors, 48.dp, 22.dp, Modifier.focusKey("less")) }
            val more = @Composable { RoundButton("Half a second later", Icons.Outlined.Add, { editor.nudge(0.5) }, colors, 48.dp, 22.dp, Modifier.focusKey("more")) }
            val here = @Composable { PillButton(if (phone) "Set here" else "Set to here", editor::setHere, colors, size, Modifier.focusKey("here"), described = false) }
            if (phone) {
                Spacer(Modifier.weight(1f))
                PillButton("Try", editor::tryIt, colors, size, Modifier.focusKey("try"), described = false)
                here(); less(); more(); saveButton()
            } else {
                less(); more(); here()
                Spacer(Modifier.weight(1f))
                PillButton("Try the skip", editor::tryIt, colors, size, Modifier.focusKey("try"), described = false)
                binButton()
            }
        }
    }
}

private fun editorTitle(editor: SkipEditorState) = if (editor.target is SkipTarget.OfRecording) "Edit ad breaks" else "Edit skip points"

@Composable
private fun AddRow(editor: SkipEditorState, size: RowSize, first: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        first()
        Text("Add", style = KobappTheme.type.body.copy(fontWeight = FontWeight.SemiBold), color = playerColors().primary, modifier = Modifier.padding(end = 8.dp))
        for (kind in editor.target.kinds) PillButton(segmentName(kind), { editor.add(kind) }, playerColors(), size, Modifier.focusKey("kind.$kind"), described = false)
    }
}

/** An end's time, which can be typed over. */
@Composable
private fun EdgeField(editor: SkipEditorState, part: SkipPart, edge: PartEdge, worded: Boolean) {
    val colors = playerColors()
    val name = if (edge == PartEdge.Start) "Start" else "End"
    val on = editor.edge == edge
    val shown = exactClock(part.edge(edge))
    var text by remember(shown) { mutableStateOf(shown) }
    val focus = LocalFocusManager.current
    Row(
        Modifier.height(48.dp).clip(RoundedCornerShape(50)).background(if (on) colors.primary else colors.soft).clickable { editor.hold(edge) }.padding(start = if (worded) 16.dp else 7.dp, end = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (worded) Text(name, style = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold), color = if (on) colors.onPrimary else colors.primary)
        BasicTextField(
            text, { text = it }, singleLine = true,
            textStyle = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold, color = colors.primary, textAlign = TextAlign.Center),
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                editor.hold(edge)
                parseClock(text)?.let { editor.moveTo(it) }
                text = shown
                focus.clearFocus()
            }),
            decorationBox = { field ->
                Box(Modifier.fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Box(Modifier.fillMaxWidth().background(colors.scrim, RoundedCornerShape(50)).padding(vertical = 6.dp), propagateMinConstraints = true) { field() }
                }
            },
            modifier = Modifier.width(if (shown.length > 5) 70.dp else 52.dp).fillMaxHeight()
                .onFocusChanged { if (it.isFocused) editor.hold(edge) }.semantics { contentDescription = "$name time" },
        )
    }
}

/** A remote does one thing at a time: which part, where it starts, where it ends, then what to do with it. */
@Composable
private fun TvSkipEditor(editor: SkipEditorState, cues: List<ThumbnailCue>, position: State<Long>, isPlaying: Boolean, onSave: () -> Unit, onLeave: () -> Unit) {
    val colors = playerColors()
    val size = rowSize(PlayerChrome.Tv)
    val step = editor.step
    val moving = step == EditStep.Start || step == EditStep.End
    val hold = remember { FocusRequester() }
    val scope = LocalFocusScope.current
    LaunchedEffect(step) {
        when (step) {
            EditStep.Start, EditStep.End -> repeat(8) { runCatching { hold.requestFocus() }; withFrameNanos { } }
            EditStep.Pick -> scope.restore("skipedit.part.${editor.part?.key}", maxFrames = 60)
            EditStep.Done -> scope.restore("skipedit.save", maxFrames = 60)
            EditStep.Add -> scope.restore(if (editor.emptied) "skipedit.save" else "skipedit.kind.${editor.target.kinds.first()}", maxFrames = 60)
        }
    }
    var held by remember { mutableStateOf(false) }
    Column(
        Modifier.focusRequester(hold).onKeyEvent { event ->
            if (event.key == Key.Back || event.key == Key.Escape) {
                if (event.type == KeyEventType.KeyDown) onLeave()
                return@onKeyEvent true
            }
            if (!moving) return@onKeyEvent false
            if (event.type == KeyEventType.KeyUp) {
                held = false
                return@onKeyEvent false
            }
            when (event.key) {
                Key.DirectionLeft, Key.DirectionRight -> {
                    val by = if (held) 5.0 else 1.0
                    held = true
                    editor.nudge(if (event.key == Key.DirectionLeft) -by else by)
                }
                Key.Spacebar, Key.MediaPlay, Key.MediaPause, Key.MediaPlayPause -> editor.togglePlay()
                Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                    if (isPlaying) editor.setHere()
                    if (editor.step == EditStep.Start) editor.focusEnd() else editor.done()
                }
                Key.DirectionUp, Key.DirectionDown -> Unit
                else -> return@onKeyEvent false
            }
            true
        }.then(if (moving) Modifier.focusable() else Modifier),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(editorTitle(editor), style = KobappTheme.type.h3, color = colors.primary, modifier = Modifier.padding(end = 8.dp))
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                editor.parts.forEachIndexed { i, part ->
                    val label = segmentName(part.type)
                    val times = if (step == EditStep.Pick && editor.parts.size < 4) "${exactClock(part.start)} to ${exactClock(part.end)}" else null
                    if (step == EditStep.Pick) PillButton(
                        label, { editor.focus(i, EditStep.Start) }, colors, size,
                        Modifier.focusKey("part.${part.key}").onFocusChanged { if (it.hasFocus && editor.index != i) editor.focus(i, EditStep.Pick) }, after = times, described = false,
                    )
                    else Box(Modifier.focusInert(true)) { PillButton(label, {}, colors, size, chosen = i == editor.index && step != EditStep.Add, described = false) }
                }
                if (step == EditStep.Pick) PillButton("Add", editor::toggleAdding, colors, size, Modifier.focusKey("add"), Icons.Outlined.Add, described = false)
            }
        }
        val part = editor.part
        if (part != null && step != EditStep.Add) {
            SkipFilmStrip(editor, cues, position, 64.dp, handles = false)
            SkipFileMap(editor)
        }
        val saveButton = @Composable { PillButton("Save", onSave, colors, size, Modifier.focusKey("save"), enabled = !editor.saving, described = false) }
        when (step) {
            EditStep.Add -> AddRow(editor, size) { if (editor.emptied) saveButton() }
            EditStep.Done -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                saveButton()
                PillButton("Try the skip", editor::tryIt, colors, size, Modifier.focusKey("try"), described = false)
                PillButton("Set it again", { editor.focus(editor.index, EditStep.Start) }, colors, size, Modifier.focusKey("again"), described = false)
                PillButton("Edit another part", { editor.focus(editor.index, EditStep.Pick) }, colors, size, Modifier.focusKey("another"), described = false)
                PillButton("Remove", editor::remove, colors, size, Modifier.focusKey("remove"), described = false)
            }
            else -> Text(
                when {
                    part == null -> ""
                    step == EditStep.Pick -> "Which part?"
                    step == EditStep.Start -> "${segmentName(part.type)} starts at ${exactClock(part.start)}"
                    else -> "${segmentName(part.type)} ends at ${exactClock(part.end)}"
                } + if (moving && isPlaying) ", playing" else "",
                style = KobappTheme.type.h3, color = colors.primary, modifier = Modifier.heightIn(min = 32.dp),
            )
        }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            when (step) {
                EditStep.Pick -> KeyHint("OK", "Edit", colors)
                EditStep.Start, EditStep.End -> {
                    KeyHint("Left Right", "1 second, hold to go faster", colors)
                    KeyHint("Play", "Watch, OK stops there", colors)
                    KeyHint("OK", if (step == EditStep.Start) "Set the start" else "Set the end", colors)
                }
                EditStep.Done -> KeyHint("OK", "Choose", colors)
                EditStep.Add -> KeyHint("OK", "Add it, then set the start", colors)
            }
            KeyHint("Back", "Leave without saving", colors)
        }
    }
}
