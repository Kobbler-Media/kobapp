package dev.kobbler.app.data

import io.ktor.client.HttpClient
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

class MaxHeightCapabilityTest {

    @Test
    fun `every way of opening a stream says how tall a picture the device can take`() = runTest {
        streamOpenStub().use { stub ->
            for (height in listOf(1080, null)) {
                val api = KobblerApi(HttpClient(), stub.url, "token", maxVideoHeight = { height })
                stub.sentCapabilities(api).forEach { (path, capabilities) ->
                    assertEquals(height?.let(::JsonPrimitive), capabilities["max_height"], "$path height=$height")
                }
            }
        }
    }
}
