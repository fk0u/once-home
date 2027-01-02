package tech.kousozo.tahoetv.core

/** ONCE as the TV's Home on TVs that do not keep that choice: some go back to their own Home at every start. Pure, so it can
 *  be tested; the launcher keeps the facts on disk. */
object HomePlace {
    /** The TV has just started. [was]: ONCE was its Home when it last looked; [mine]: it still is; [helper]: the Home-button
     *  helper brings ONCE up by itself; [tripped]: ONCE kept closing here, so the TV's own Home must stay. */
    @JvmStatic fun openAtStart(was: Boolean, mine: Boolean, helper: Boolean, tripped: Boolean): Boolean = was && !mine && !helper && !tripped

    /** Lost for the [losses]th time: asking Android's own question again would only be forgotten again, so offer the helper. */
    @JvmStatic fun offerHelper(losses: Int): Boolean = losses >= 2
}
