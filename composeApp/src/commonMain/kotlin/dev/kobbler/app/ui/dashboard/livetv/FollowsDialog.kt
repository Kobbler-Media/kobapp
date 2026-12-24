package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.rememberFocusOnAppear
import dev.kobbler.kobfocus.focusKeyGroup

/** Everything followed, on the air or not: a show between seasons has no card to unfollow it from. */
@Composable
internal fun FollowsDialog(follows: Follows, onDismiss: () -> Unit) {
    val entry = rememberFocusOnAppear()
    // Kept as opened, so an unfollowed one can be taken back.
    val listed = remember { follows.items }
    GuideDialog(onDismiss) {
        PanelBody {
            PanelTitle("Following")
            if (listed.isEmpty()) PanelText("Follow a show or a team with its star and it turns up here, and in Favs whenever it is on.")
            listed.forEach { follow ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().focusKeyGroup("follow.${follow.id}")) {
                    Text(follow.term, style = KobappTheme.type.body, color = KobappTheme.colors.textHi, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    FollowStar(follow.term, follow.match, follows)
                }
            }
            PanelActions { PanelButton("Done", focusRequester = entry, onClick = onDismiss) }
        }
    }
}
