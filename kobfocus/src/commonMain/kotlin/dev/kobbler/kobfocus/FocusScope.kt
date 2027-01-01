package dev.kobbler.kobfocus

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester

/**
 * Focus memory for one screen or layer. Records which keyed element last held focus
 * and can hand it back after the screen is recomposed from scratch.
 */
@Stable
class FocusScope {
    private val requesters = mutableMapOf<String, FocusRequester>()
    private val preferred = mutableSetOf<String>()
    private val chrome = mutableSetOf<String>()
    private var lastFocusedKey: String? = null

    // What holds focus *now*, as opposed to what held it last. The two diverge whenever
    // focus is taken away without being handed on — a layer going [focusInert] behind an
    // overlay being the case that matters — and only the live one can answer "did that
    // request land". Asking the memory instead made the control that opened the overlay
    // answer yes for itself, so entry focus settled on an element nothing could reach
    // and the panel came up with a dead D-pad.
    private var focusedKey: String? = null

    /** What holds focus now. Null means the D-pad has nothing to move from. */
    val focused: String? get() = focusedKey

    // Observable so a host can re-attempt entry focus as targets appear. A screen whose
    // content comes off the network registers its first one well after the host's effect
    // starts, and a fixed frame budget simply expired against it.
    private val registrationCount = mutableIntStateOf(0)
    val registrations: Int get() = registrationCount.intValue

    fun register(
        key: String,
        requester: FocusRequester,
        preferredEntry: Boolean = false,
        entryEligible: Boolean = true,
    ) {
        requesters[key] = requester
        firstSeen += key
        if (preferredEntry) preferred += key else preferred -= key
        if (entryEligible) chrome -= key else chrome += key
        registrationCount.intValue++
    }

    /**
     * Guarded against the reorder case: a departing node must not evict the entry a
     * newly-attached node just claimed for the same key.
     */
    fun unregister(key: String, requester: FocusRequester) {
        if (requesters[key] === requester) {
            requesters.remove(key)
            preferred -= key
            chrome -= key
        }
    }

    // Removing the focused node — a "Want" button that is replaced by a marker once
    // pressed — drops focus to nowhere, and nothing in Compose hands it on. The next control
    // along in its group takes its place on screen, then the next group along in the one
    // around it. It stops short of keys with no group: a closing dialog's are among those,
    // and its heirs would be the page's, which has its own focus back by then.
    // "Along" is first-seen order: nodes re-register whenever their modifier chain is
    // rebuilt, so the live registry's order drifts away from the layout's.
    private val firstSeen = LinkedHashSet<String>()
    private val vanished = mutableStateOf<String?>(null)
    internal val vanishedHeirs: List<String>? get() = vanished.value?.let(::heirsOf)

    internal fun onVanished(key: String) {
        if ('.' in key) vanished.value = key
    }

    private fun heirsOf(key: String): List<String> {
        val heirs = linkedSetOf(key)
        var group = key.substringBeforeLast('.', "")
        while (group.isNotEmpty()) {
            val inside = firstSeen.filter { it.startsWith("$group.") }
            val at = inside.indexOf(key)
            heirs += inside.drop(at + 1)
            heirs += inside.take(at.coerceAtLeast(0)).reversed()
            group = group.substringBeforeLast('.', "")
        }
        return heirs.toList()
    }

    /** What held focus went and left nobody to take it, as an error's Retry does, so whatever is shown next may. */
    internal var orphaned by mutableStateOf(false)
        private set

    internal suspend fun handOffVanished() {
        val gone = vanished.value ?: return
        vanished.value = null
        withFrameNanos { }
        if (focusedKey != null) return
        for (key in heirsOf(gone)) {
            if (requesters[key]?.takesFocus(key) == true) return
        }
        orphaned = true
    }

    /** What coming back to the page gives focus to, for as long as it keeps it: the viewer's own place, so nothing else may claim it. */
    var returnedTo: String? = null
        private set

    internal suspend fun returnTo(key: String?): Boolean {
        returnedTo = key
        return focusWhenThere(key, RESTORE_FRAMES)
    }

    // The page itself is choosing, or chose, where it starts, as a calendar does with today.
    private var pageClaimed = false

    /** [returnTo] for a page shown afresh, which gives way to a start the page chose itself. */
    internal suspend fun reenterAt(key: String?): Boolean {
        if (pageClaimed) return false
        returnedTo = key
        return focusWhenThere(key, RESTORE_FRAMES) { pageClaimed }
    }

    fun onFocused(key: String) {
        orphaned = false
        if (key != returnedTo) returnedTo = null
        lastFocusedKey = key
        focusedKey = key
    }

    fun onBlurred(key: String) {
        if (focusedKey == key) focusedKey = null
    }

    fun save(): String? = lastFocusedKey

    /**
     * Restores focus to [key], waiting for the target to appear.
     *
     * A restore is issued before layout has placed the node it names — lazy rails in
     * particular compose their items over several frames — so this retries across up to
     * [maxFrames] frames rather than failing on the first attempt. A key nothing has
     * registered is offered to the [focusReveal] whose group encloses it.
     * Returns true once focus is taken.
     */
    suspend fun restore(key: String?, maxFrames: Int = RESTORE_FRAMES): Boolean {
        pageClaimed = key != null
        return focusWhenThere(key, maxFrames).also { pageClaimed = it }
    }

    private suspend fun focusWhenThere(key: String?, maxFrames: Int, yielded: () -> Boolean = { false }): Boolean {
        if (key == null) return false
        var revealed = false
        repeat(maxFrames) {
            if (yielded()) return false
            val requester = requesters[key]
            if (requester != null && requester.takesFocus(key)) return true
            if (requester == null && !revealed) revealed = reveal(key)
            withFrameNanos { }
        }
        return false
    }

    private val revealers = mutableMapOf<String, suspend (String) -> Boolean>()

    fun registerReveal(prefix: String, reveal: suspend (String) -> Boolean) {
        revealers[prefix] = reveal
    }

    fun unregisterReveal(prefix: String, reveal: suspend (String) -> Boolean) {
        if (revealers[prefix] === reveal) revealers.remove(prefix)
    }

    private suspend fun reveal(key: String): Boolean {
        for ((prefix, reveal) in revealers) {
            val relative = when {
                prefix.isEmpty() -> key
                key.startsWith("$prefix.") -> key.substring(prefix.length + 1)
                else -> continue
            }
            if (reveal(relative)) return true
        }
        return false
    }

    /**
     * A refusal costs nothing, and only a grant waits a frame to be confirmed against what
     * the key's own node reports holding. A touchscreen refuses every clickable, so a frame
     * spent per refusal kept a page of episode rows waking the UI thread at every vsync for
     * minutes; and a grant is not trusted alone, since a target behind an inert layer
     * reports one and then holds nothing. Focus that landed and has already been moved on by the
     * viewer counts: asking again would take it back from where they went.
     */
    private suspend fun FocusRequester.takesFocus(key: String): Boolean {
        if (!runCatching { requestFocus() }.getOrDefault(false)) return false
        val landed = focusedKey == key
        withFrameNanos { }
        return focusedKey == key || (landed && focusedKey != null)
    }

    /**
     * Focuses the first target that will take it, in registration (composition) order.
     *
     * The deterministic escape from a focus black hole: pinning entry focus to one
     * named element breaks silently the moment that element is conditional, leaving
     * the screen with nothing focused and the D-pad dead.
     *
     * Three passes: the opted-in entry, then content, then chrome. A browse screen's
     * alphabet bar and filter pills come from their own requests and register whenever
     * those land, so a single composition-order pass hands entry focus to whichever race
     * finished first — the letter "A", or a filter pill, rather than the row the viewer
     * came to look at. Chrome is still tried last so a screen that is nothing but chrome
     * does not end up with a dead D-pad.
     *
     * Only the content and chrome passes are held for the full [maxFrames], and a pass
     * with no candidates while content is already registered gives up at once rather
     * than spinning. At mount that is almost always the entry pass: nothing has opted
     * in, and holding it open buys a third of a second of dead D-pad. Registered chrome
     * alone does not count — it composes before a lazy rail below it registers — so a
     * screen that really is nothing but chrome waits out both earlier passes first.
     */
    suspend fun focusFirst(maxFrames: Int = 24): Boolean {
        if (focusFrom({ preferred.toList() }, PREFERRED_ENTRY_FRAMES)) return true
        if (focusFrom({ inEntryOrder().filter { it !in chrome } }, maxFrames)) return true
        return focusFrom(::inEntryOrder, maxFrames)
    }

    // A later pass can be the one polling when a slow page registers, all of it in one frame.
    private fun inEntryOrder() = requesters.keys.sortedBy { if (it in preferred) 0 else if (it in chrome) 2 else 1 }

    private suspend fun focusFrom(keys: () -> List<String>, maxFrames: Int): Boolean {
        repeat(maxFrames) {
            val candidates = keys()
            // Nothing this pass can ever hit, but content exists — waiting only delays the
            // pass that can. A registry of nothing but chrome instead means the content has
            // not registered yet (lazy rails register during measure), so that keeps
            // waiting rather than handing entry to the chrome composed above it.
            if (candidates.isEmpty() && requesters.keys.any { it !in chrome }) return false
            for (key in candidates) {
                if (requesters[key]?.takesFocus(key) == true) return true
            }
            withFrameNanos { }
        }
        return false
    }

    private companion object {
        const val PREFERRED_ENTRY_FRAMES = 8
        const val RESTORE_FRAMES = 8
    }
}

/**
 * Detached scope used outside any [FocusScopeHost].
 *
 * [focusKey] has to be safe to apply anywhere — pre-auth screens and the fullscreen
 * player live outside the navigation host, and throwing there would turn a missing
 * host into a crash. Keys registered here simply have no memory.
 */
val LocalFocusScope = staticCompositionLocalOf { FocusScope() }
