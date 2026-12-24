package dev.kobbler.app.platform

internal fun onPageHide(callback: () -> Unit): Unit = js("window.addEventListener('pagehide', () => callback())")

// The browser finishes a keepalive request after the page has gone and drops any other.
internal fun deleteWhileLeaving(url: String, authorization: String): Unit = js(
    """{
    fetch(url, { method: 'DELETE', keepalive: true, headers: { Authorization: authorization } }).catch(() => {});
}""",
)
