package tech.kousozo.tahoetv.core

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LocalTvPromoTest {
    @Test fun advertsInNamesAreDropped() {
        assertTrue(LocalTv.isPromo("0. https://t.me/semar_123"))
        assertTrue(LocalTv.isPromo("JOIN OUR TELEGRAM"))
        assertTrue(LocalTv.isPromo("Info: wa.me/62812"))
        assertTrue(LocalTv.isPromo("Donasi via Saweria"))
    }

    @Test fun realChannelsStay() {
        for (n in listOf("Trans TV", "RCTI", "Kompas TV", "beIN Sports 1", "Metro TV HD", "Net TV", "MTV Live", "TVRI"))
            assertFalse(LocalTv.isPromo(n), n)
    }
}
