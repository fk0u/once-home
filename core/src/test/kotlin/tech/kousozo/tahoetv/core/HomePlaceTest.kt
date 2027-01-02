package tech.kousozo.tahoetv.core

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HomePlaceTest {
    @Test fun aTvThatForgotOnceOpensItAtTheNextStart() = assertTrue(HomePlace.openAtStart(was = true, mine = false, helper = false, tripped = false))

    @Test fun otherwiseTheStartIsLeftAlone() {
        assertFalse(HomePlace.openAtStart(was = false, mine = false, helper = false, tripped = false)) // never chosen
        assertFalse(HomePlace.openAtStart(was = true, mine = true, helper = false, tripped = false))   // Android opens it already
        assertFalse(HomePlace.openAtStart(was = true, mine = false, helper = true, tripped = false))
        assertFalse(HomePlace.openAtStart(was = true, mine = false, helper = false, tripped = true))   // it crashes here: no trap
    }

    @Test fun theSecondLossOffersTheHelper() { assertFalse(HomePlace.offerHelper(1)); assertTrue(HomePlace.offerHelper(2)) }
}
