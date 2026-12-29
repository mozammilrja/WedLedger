package com.wedledger.app.cloud

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.auth.AuthCredential
import com.wedledger.app.Drawing
import com.wedledger.app.World
import com.wedledger.core.model.rupees
import com.wedledger.core.ui.LocalCloudPages
import com.wedledger.core.ui.LocalStanding
import com.wedledger.core.ui.Scr
import com.wedledger.core.ui.Standing
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The pages of the edition with an account, over a made-up cloud, in every state they can be in. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
class DrawCloud : Drawing(0, 1, "90") {
    private val me = AccountIdentity("u1", "aarav.sharma@example.in", verified = true, password = true, google = true)
    private val link = Link("u1", "u1_demo", "demo", 14, 3, AT, "pending", 0, 0)
    private val out = CloudState(there = true, google = true)
    private val base =
        out.copy(
            user = me,
            links = listOf(link),
            waiting = mapOf("u1_demo" to listOf("expenses" to 2L, "guests" to 1L)),
            log = mapOf("u1_demo" to listOf(Passed(14, true, 17, AT), Passed(13, false, 4, AT - 3_600_000))),
        )
    private val bride = Grant(Role.GUESTS, Part.BRIDE, "", setOf(Area.GUESTS, Area.EVENTS))
    private val family =
        base.copy(
            relatives =
                listOf(
                    Relative("u2", "meera.kapoor@example.in", Grant(Role.ADMIN, Part.BOTH, "", Area.entries.toSet())),
                    Relative("u3", "rahul.verma@example.in", bride),
                ),
            invitations =
                listOf(
                    Invitation(
                        "i1",
                        "u1_demo",
                        "uncle.rahul@example.in",
                        me.email,
                        Grant(Role.VIEWER, Part.GROOM, "", Area.entries.toSet()),
                    )
                ),
            offers = listOf(Invitation("i2", "u9_x", me.email, "zoya@example.in", bride)),
            memberships = listOf(Membership("u9_y", "kabir@example.in", bride)),
            posts =
                listOf(
                    Post(
                        "p1",
                        "u2",
                        Area.FINANCE,
                        Part.BOTH,
                        "",
                        "Florist got 15000 in cash",
                        "Receipt is with me.",
                        AT,
                    ),
                    Post("p2", "u1", Area.EVENTS, Part.BOTH, "", "Sangeet starts at 7", "", AT - 7_200_000),
                ),
        )

    private fun state(l: Link) = base.copy(links = listOf(l))

    private fun clash(key: String, title: String, a: Int?, b: Int?) =
        Clash(
            RowKey("expenses", key),
            Version(a == null, title, a?.rupees, AT - 240_000),
            Version(b == null, title, b?.rupees, AT - 120_000),
        )

    private val states: Map<Scr, Map<String, CloudState>> =
        mapOf(
            Scr.A01 to
                mapOf(
                    "" to out,
                    "nocloud" to CloudState(),
                    "wrong" to out.copy(feedback = Feedback.INVALID),
                    "busy" to out.copy(busy = true),
                ),
            Scr.A02 to mapOf("" to out, "taken" to out.copy(feedback = Feedback.COLLISION)),
            Scr.A03 to mapOf("" to out, "sent" to out.copy(feedback = Feedback.RESET)),
            Scr.A04 to
                mapOf(
                    "" to base,
                    "guest" to out,
                    "unverified" to
                        out.copy(user = me.copy(verified = false, google = false), feedback = Feedback.VERIFY),
                ),
            Scr.SY01 to
                mapOf(
                    "" to base,
                    "out" to out,
                    "new" to base.copy(links = emptyList(), log = emptyMap()),
                    "synced" to state(link.copy(pending = 0, state = "synced")),
                    "reader" to state(link.copy(pending = 0, state = "reader")),
                    "conflict" to state(link.copy(state = "conflict")),
                    "offline" to state(link.copy(state = "offline")).copy(online = false),
                    "elsewhere" to
                        base.copy(
                            copies = listOf(CloudCopy("u1_7", "7", AT, 22), CloudCopy("u1_8", "8", AT - 90_000_000, 1))
                        ),
                    "notice" to
                        base.copy(
                            outdated = true,
                            settings =
                                CloudSettings(
                                    syncEnabled = false,
                                    messageEn = "Back at 6 PM.",
                                    messageHi = "शाम 6 बजे फिर चालू।",
                                ),
                        ),
                ),
            Scr.SY02 to
                mapOf(
                    "" to
                        state(link.copy(state = "conflict"))
                            .copy(
                                clashes =
                                    listOf(
                                        clash("a", "Royal Marigold Florals", 145_000, 142_000),
                                        clash("b", "Stage lights", 18_000, null),
                                    )
                            ),
                    "easy" to state(link.copy(state = "conflict")).copy(clashes = emptyList()),
                    "calm" to state(link.copy(pending = 0, state = "synced")).copy(waiting = emptyMap()),
                    "none" to base.copy(links = emptyList()),
                    "unsound" to
                        state(link.copy(state = "conflict")).copy(clashes = emptyList(), feedback = Feedback.UNSOUND),
                ),
            Scr.SY03 to mapOf("" to state(link.copy(state = "quota")), "calm" to base),
            Scr.CO01 to mapOf("" to base, "local" to base.copy(links = emptyList())),
            Scr.CO02 to
                mapOf(
                    "" to family,
                    "alone" to
                        base.copy(
                            relatives = emptyList(),
                            invitations = emptyList(),
                            offers = emptyList(),
                            memberships = emptyList(),
                        ),
                    "board" to family,
                    "member" to family.copy(links = emptyList()),
                ),
        )

    private val desk = Fake()

    override fun isMine(s: Scr) = s.cloud

    override fun scenes(world: World, s: Scr) =
        states.getValue(s).keys.associateWith { k ->
            when (k) {
                "board" -> "u1_demo"
                "member" -> "u9_y"
                else -> null
            }
        }

    override fun before(s: Scr, scene: String) {
        desk.state.value = states.getValue(s).getValue(scene)
    }

    @Composable
    override fun Around(content: @Composable () -> Unit) =
        CompositionLocalProvider(
            LocalCloudDesk provides desk,
            LocalCloudPages provides true,
            LocalStanding provides Standing.SYNCED,
            content = content,
        )

    /** Shows what it was given and does nothing. */
    private class Fake : CloudDesk {
        override val state = MutableStateFlow(CloudState())

        override fun account(
            action: AccountAction,
            context: Context,
            language: String,
            email: String,
            password: String,
            replacement: String,
            pickGoogle: suspend () -> AuthCredential,
        ) = Unit

        override fun dismiss() = Unit

        override fun look(wedding: String?, what: Look) = Unit

        override fun start(wedding: String) = Unit

        override fun sync(l: Link) = Unit

        override fun stop(l: Link, alsoInCloud: Boolean) = Unit

        override fun restore(c: CloudCopy, then: (String) -> Unit) = Unit

        override fun writeHere(l: Link) = Unit

        override fun settle(l: Link, mine: Set<RowKey>) = Unit

        override fun takeCloud(l: Link) = Unit

        override fun invite(l: Link, email: String, g: Grant, then: () -> Unit) = Unit

        override fun drop(i: Invitation) = Unit

        override fun change(l: Link, r: Relative, g: Grant) = Unit

        override fun remove(l: Link, r: Relative) = Unit

        override fun accept(i: Invitation) = Unit

        override fun leave(m: Membership) = Unit

        override fun board(project: String, g: Grant?) = Unit

        override fun post(
            project: String,
            g: Grant?,
            a: Area,
            part: Part,
            title: String,
            note: String,
            then: () -> Unit,
        ) = Unit

        override fun unpost(project: String, g: Grant?, p: Post) = Unit
    }

    private companion object {
        const val AT = 1_825_044_120_000
    }
}
