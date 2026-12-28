package dev.kobbler.app.platform.linux

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/** dbus-java finds members by reflection, which a native image only allows for the types its metadata lists. */
class DBusNativeImageTest {

    private val entries: List<JsonObject> by lazy {
        val metadata = javaClass.getResource("/META-INF/native-image/dev.kobbler/kobapp/reachability-metadata.json")?.readText() ?: "{}"
        (Json.parseToJsonElement(metadata).jsonObject["reflection"] as? JsonArray).orEmpty().map(JsonElement::jsonObject)
    }

    @Test
    fun everyExportedInterfaceIsListedWithItsMethods() {
        val listed = entries.filter { it["allDeclaredMethods"]?.jsonPrimitive?.content == "true" }
            .mapNotNull { (it["type"] as? JsonPrimitive)?.content }
        val exported = MprisService::class.java.interfaces.filter { it.isInterface && it != AutoCloseable::class.java }
        assertEquals(emptyList(), (exported + ScreenSaver::class.java).map { it.name } - listed.toSet())
    }

    @Test
    fun everyRemoteInterfaceIsListedAsAProxy() {
        val proxies = entries.mapNotNull { (it["type"] as? JsonObject)?.get("proxy") as? JsonArray }
            .map { proxy -> proxy.map { it.jsonPrimitive.content } }
        assertEquals(true, listOf(ScreenSaver::class.java.name) in proxies, "$proxies")
    }
}
