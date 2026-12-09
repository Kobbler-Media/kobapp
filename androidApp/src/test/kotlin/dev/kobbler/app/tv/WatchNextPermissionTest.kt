package dev.kobbler.app.tv

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The TV provider refuses every Watch Next insert, update and delete from a package that has not
 * asked for this, and the launcher row stays as it was last written.
 */
class WatchNextPermissionTest {
    @Test
    fun theAppAsksToWriteTheWatchNextRow() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue(
            manifest.contains("""<uses-permission android:name="com.android.providers.tv.permission.WRITE_EPG_DATA" />"""),
        )
    }
}
