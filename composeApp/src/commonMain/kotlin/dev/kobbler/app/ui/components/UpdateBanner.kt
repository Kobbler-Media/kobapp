package dev.kobbler.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.AppUpdate
import dev.kobbler.app.data.KobupUpdater
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.safeTopPadding

@Composable
fun UpdateBanner(
    update: AppUpdate?,
    modifier: Modifier = Modifier,
) {
    var dismissed by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = update != null && !dismissed,
        enter = slideInVertically { -it },
        exit = slideOutVertically { -it },
        modifier = modifier,
    ) {
        val u = update ?: return@AnimatedVisibility
        val colors = KobappTheme.colors
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
                .background(colors.elev2)
                .safeTopPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Icon(Lucide.ArrowDownToLine, null, tint = colors.action, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))

            Text(
                "Update available: v${u.versionName}",
                style = KobappTheme.type.body,
                color = colors.textHi,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )

            Spacer(Modifier.width(8.dp))

            KobButton("Update", { KobupUpdater.openForUpdate() }, style = KobButtonStyle.Primary, size = KobButtonSize.Small)
            Spacer(Modifier.width(4.dp))
            IconBtn(Lucide.X, "Dismiss", focusKey = "update.dismiss", tint = colors.textMd, onClick = { dismissed = true })
        }
    }
}
