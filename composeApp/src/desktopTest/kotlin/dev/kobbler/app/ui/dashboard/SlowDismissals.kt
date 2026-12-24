package dev.kobbler.app.ui.dashboard

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestPipeline
import io.ktor.http.encodedPath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** A dismissal still on its way when the card that sent it is gone. */
internal fun slowDismissals() = HttpClient().apply {
    requestPipeline.intercept(HttpRequestPipeline.Before) {
        if (context.url.encodedPath.endsWith("/up-next/dismiss")) withContext(Dispatchers.Default) { delay(700) }
    }
}
