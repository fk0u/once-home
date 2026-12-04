package tech.kousozo.tahoetv.core

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VersionPolicyTest {
    private val json = """{"tv":{"min":"4.0.1","blocked":["3.9.0"],"message":"Please update"},"phone":{"min":"","blocked":[],"message":""}}"""

    @Test fun belowMinimumOrBlockedIsBlocked() {
        val tv = VersionPolicy.parse(json, "tv")
        assertTrue(VersionPolicy.blocks(tv, "4.0.0"))
        assertTrue(VersionPolicy.blocks(tv, "3.9.0"))
        assertFalse(VersionPolicy.blocks(tv, "4.0.1"))
        assertFalse(VersionPolicy.blocks(tv, "4.1"))
    }

    @Test fun emptyRuleOrOfflineNeverBlocks() {
        assertFalse(VersionPolicy.blocks(VersionPolicy.parse(json, "phone"), "1.0"))
        assertFalse(VersionPolicy.blocks(null, "1.0"))
        assertFalse(VersionPolicy.blocks(VersionPolicy.parse("not json", "tv"), "1.0"))
    }
}
