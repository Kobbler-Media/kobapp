@file:OptIn(coil3.annotation.ExperimentalCoilApi::class)

package dev.kobbler.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.setSingletonImageLoaderFactory
import dev.kobbler.app.data.AppForeground
import dev.kobbler.app.data.AuthScreen
import dev.kobbler.app.data.AuthState
import dev.kobbler.app.data.SharedHttp
import dev.kobbler.app.data.imageAuthToken
import dev.kobbler.app.data.kobImageLoader
import dev.kobbler.app.offline.Offline
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.platform.defaultFormFactor
import dev.kobbler.app.platform.imageCacheDir
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.kobfocus.FocusScopeHost
import dev.kobbler.kobfocus.FocusVisibility
import dev.kobbler.kobfocus.LocalFocusVisibility
import dev.kobbler.kobfocus.trackFocusVisibility
import dev.kobbler.kobfocus.LocalFocusScopeStore
import dev.kobbler.kobfocus.rememberFocusScopeStore
import dev.kobbler.app.ui.auth.PinLoginScreen
import dev.kobbler.app.ui.focusRippleLocals
import dev.kobbler.app.ui.auth.ProfilePickerScreen
import dev.kobbler.app.ui.components.RefreshWatchStateOnFocus
import dev.kobbler.app.ui.navigation.AdaptiveScaffold
import dev.kobbler.app.ui.navigation.BackInterceptors
import dev.kobbler.app.ui.navigation.LocalBackInterceptors
import dev.kobbler.app.watchnext.HomeWatchNextProfileSync
import io.ktor.client.*

@Composable
fun App(
    formFactor: FormFactor = defaultFormFactor(),
    onToggleFullscreen: (() -> Unit)? = null,
    isFullscreen: Boolean = false,
    backs: BackInterceptors = remember { BackInterceptors() },
) {
    val scope = rememberCoroutineScope()
    val auth = remember { AuthState(scope, formFactor) }

    // Falls back to any linked profile's token so the picker can load avatars before a
    // profile is confirmed.
    val imageHttpClient = remember {
        SharedHttp.imageClient { url -> imageAuthToken(url, auth.currentProfile, auth.profiles) }
    }

    setSingletonImageLoaderFactory { context ->
        kobImageLoader(context, imageHttpClient, imageCacheDir(context)) { url -> Offline.engine?.store?.imageBytes(url) }
    }

    RefreshWatchStateOnFocus(LocalWindowInfo.current.isWindowFocused)
    HomeWatchNextProfileSync(auth)

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.currentStateFlow.collect { AppForeground.set(it.isAtLeast(Lifecycle.State.STARTED)) }
    }

    val focusVisibility = remember { FocusVisibility(visible = formFactor == FormFactor.TV) }
    KobappTheme(formFactor = formFactor) {
        // The one full-screen background under every screen; the window draws none.
        Box(Modifier.fillMaxSize().trackFocusVisibility(focusVisibility).background(KobappTheme.colors.bg)) {
            androidx.compose.runtime.CompositionLocalProvider(
                LocalFocusVisibility provides focusVisibility,
                *focusRippleLocals(keyed = focusVisibility.visible),
                dev.kobbler.app.data.LocalAuthState provides auth,
                LocalFocusScopeStore provides rememberFocusScopeStore(),
                LocalBackInterceptors provides backs,
            ) {
                when (auth.screen) {
                    AuthScreen.Loading -> {} // Brief flash while checking stored token
                    AuthScreen.Login -> FocusScopeHost(id = AuthScreen.Login) { PinLoginScreen(auth) }
                    AuthScreen.Picker -> FocusScopeHost(id = AuthScreen.Picker) { ProfilePickerScreen(auth, formFactor) }
                    AuthScreen.LoggedIn -> AdaptiveScaffold(auth, formFactor, onToggleFullscreen, isFullscreen)
                }
            }
        }
    }
}
