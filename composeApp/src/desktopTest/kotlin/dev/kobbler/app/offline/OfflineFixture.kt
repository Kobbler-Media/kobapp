package dev.kobbler.app.offline

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import java.io.File

/** The store may be writing its index: a directory deleted under it fails whichever test runs next. */
fun CoroutineScope.stopAndDelete(root: File) {
    val work = coroutineContext.job
    runBlocking { work.cancelAndJoin() }
    root.deleteRecursively()
}
