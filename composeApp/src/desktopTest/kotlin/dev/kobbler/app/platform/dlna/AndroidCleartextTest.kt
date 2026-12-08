package dev.kobbler.app.platform.dlna

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** A renderer is reached over plain HTTP at whatever LAN address it has; Android refuses that unless told otherwise. */
class AndroidCleartextTest {
    @Test
    fun `android lets the app reach a renderer over plain HTTP`() {
        val config = File("../androidApp/src/main/res/xml/network_security_config.xml").readText()
        assertTrue(Regex("""<base-config[^>]*cleartextTrafficPermitted="true"""").containsMatchIn(config), config)
    }
}
