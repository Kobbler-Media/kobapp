package dev.kobbler.app.ui.dashboard.iptv

import kotlin.test.Test
import kotlin.test.assertEquals

class IptvNameTest {
    @Test
    fun wrappingGoesAndTheRestStays() {
        for ((name, want) in listOf(
            "BBC One" to "BBC One",
            "UK: Sky Sports 1 FHD" to "Sky Sports 1 FHD",
            "UK-NOWTV| TNT SPORT 2 FHD" to "TNT SPORT 2 FHD",
            "CA| TNT Sports 3 4K" to "TNT Sports 3 4K",
            "DE - History HD" to "History HD",
            "[US] ESPN" to "[US] ESPN",
            "ITV - Wales" to "ITV - Wales",
            "UK| KIDZ ONLY! - DIRECT ᴴᴰ" to "KIDZ ONLY! - DIRECT",
            "SI| A KANAL ⱽᴵᴾ ᴿᴬᵂ" to "A KANAL",
            "UK: 5 SELECT ◉" to "5 SELECT",
            "NHL | 14 -" to "NHL | 14 -",
            "UK:" to "UK:",
        )) assertEquals(want, iptvName(name), name)
    }
}
