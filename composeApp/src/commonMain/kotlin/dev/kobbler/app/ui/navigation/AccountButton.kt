package dev.kobbler.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LocalAuthState
import dev.kobbler.app.data.Profile
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.auth.ProfileAvatar
import dev.kobbler.app.ui.components.MenuOpenShade
import dev.kobbler.app.ui.components.PillRadius
import dev.kobbler.app.ui.components.TvFocusScale
import dev.kobbler.app.ui.components.tvAutoGlow
import dev.kobbler.app.ui.dashboard.NotificationsPanel

/** The avatar in a desktop window's top corner, with the account menu and the inbox under it. */
@Composable
internal fun AccountButton(nav: NavigationState, api: KobblerApi, tabs: List<Destination.Tab>, opens: AccountOpens) {
    var menu by remember { mutableStateOf(false) }
    var inbox by remember { mutableStateOf(false) }
    val anchor = remember { FocusRequester() }
    val colors = KobappTheme.colors
    val unread = nav.unread
    Box {
        Box {
            Box(
                Modifier
                    .size(44.dp)
                    .focusRequester(anchor)
                    .tvAutoGlow(PillRadius, TvFocusScale.None)
                    .clip(CircleShape)
                    .background(if (menu) MenuOpenShade else Color.Transparent)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Button) { menu = true }
                    .semantics {
                        contentDescription = "Account"
                        if (unread > 0) stateDescription = "$unread unread"
                    },
                contentAlignment = Alignment.Center,
            ) {
                AccountAvatar(LocalAuthState.current.currentProfile, if (menu) 36.dp else 40.dp)
            }
            if (unread > 0) {
                Box(Modifier.align(Alignment.BottomEnd).offset((-1).dp, (-1).dp).size(12.dp).background(colors.bg, CircleShape), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(8.dp).background(colors.action, CircleShape))
                }
            }
        }
        AccountMenu(menu, anchor, api, unread, tabs, AccountOpens(opens.tab, { inbox = true }, opens.activity, opens.wanted, opens.profile, opens.signOut)) { menu = false }
        if (inbox) {
            NotificationsPanel(
                api,
                onOpenLink = { link -> inbox = false; linkDestination(link)?.let(nav::navigate) },
                onRead = nav::recountUnread,
                onClose = { inbox = false; runCatching { anchor.requestFocus() } },
            )
        }
    }
}

@Composable
internal fun AccountAvatar(profile: Profile?, size: Dp) {
    if (profile != null) return ProfileAvatar(profile, size)
    Box(Modifier.size(size).background(KobappTheme.colors.accAudio, CircleShape), contentAlignment = Alignment.Center) {
        Text("K", color = KobappTheme.colors.bg, style = KobappTheme.type.bodySm)
    }
}
