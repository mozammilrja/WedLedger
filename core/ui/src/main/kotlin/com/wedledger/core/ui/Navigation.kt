package com.wedledger.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation.NavController
import com.wedledger.core.designsystem.Sym
import kotlinx.serialization.Serializable

/** The five tabs, and the screen each of them opens. */
enum class Tab(val icon: String) {
    HOME(Sym.Home),
    EVENTS(Sym.Event),
    LEDGER(Sym.ReceiptLong),
    SCAN(Sym.QrCodeScanner),
    MORE(Sym.Apps);

    val start
        get() =
            when (this) {
                HOME -> Scr.S021
                EVENTS -> Scr.S041
                LEDGER -> Scr.S400
                SCAN -> Scr.S301
                MORE -> Scr.S027
            }
}

/** Where the user is: a screen and what it shows, usually the id of a record. */
@Serializable data class At(val screen: String, val arg: String? = null)

/**
 * Moves between screens. A second tap while a screen is still opening does nothing. [replaced] is for tests, which only
 * want to know where it would go.
 */
class Go(private val nav: NavController?, private val replaced: ((At) -> Unit)? = null) {
    private var last = 0L

    /**
     * The second of two quick taps often lands on the next page, where a button stands in the same place. So nothing
     * opens within the time of a double tap.
     */
    private fun once(f: () -> Unit) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - last <= android.view.ViewConfiguration.getDoubleTapTimeout()) return
        last = now
        f()
    }

    /** Tells a test where this leads, or does it. */
    private fun lead(to: At, f: (NavController) -> Unit) {
        if (replaced != null) replaced.invoke(to) else nav?.let(f)
    }

    operator fun invoke(s: Scr, arg: String? = null) {
        val to = At(s.id, arg)
        if (replaced != null) replaced.invoke(to) else once { nav?.navigate(to) }
    }

    fun back() {
        lead(At("back")) { if (!it.popBackStack()) it.navigate(At(Scr.S021.id)) }
    }

    fun tab(t: Tab) {
        val to = At(t.start.id)
        if (replaced != null) replaced.invoke(to)
        else
            once {
                nav?.navigate(to) {
                    popUpTo(0) { inclusive = t == Tab.HOME }
                    if (t != Tab.HOME) popUpTo(At(Scr.S021.id))
                    launchSingleTop = true
                }
            }
    }

    /** Leaves the form it is called from, so "back" doesn't lead into it again. */
    fun instead(s: Scr, arg: String? = null) =
        lead(At(s.id, arg)) {
            it.popBackStack()
            it.navigate(At(s.id, arg))
        }

    /** Back to a screen that is still open below, past everything that was opened from it. */
    fun backTo(s: Scr) = lead(At(s.id)) { if (!it.popBackStack(At(s.id), false) && !it.popBackStack()) home() }

    fun home() = lead(At(Scr.S021.id)) { it.navigate(At(Scr.S021.id)) { popUpTo(0) { inclusive = true } } }
}

val LocalGo = staticCompositionLocalOf { Go(null) }

/** Every screen of the app, registered by the feature that draws it. A test checks that all 447 are here. */
class Screens {
    private val all = LinkedHashMap<Scr, @Composable (String?) -> Unit>()
    val known: Set<Scr>
        get() = all.keys

    fun screen(s: Scr, content: @Composable (arg: String?) -> Unit) {
        check(all.put(s, content) == null) { "$s is registered twice" }
    }

    operator fun get(s: Scr) = all[s]
}
