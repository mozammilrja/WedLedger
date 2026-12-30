package com.wedledger.app.cloud

import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.firestore.FirebaseFirestoreException
import com.wedledger.app.MainActivity
import com.wedledger.app.Robot
import com.wedledger.core.common.Outcome
import com.wedledger.core.data.*
import com.wedledger.core.database.WedLedgerDatabase
import com.wedledger.core.finance.Books
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.Scr
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The edition with an account against the Firebase emulators on the computer: the real app, the real encrypted
 * database, the real rules. Needs a build with -PuseFirebaseEmulators=true; scripts/cloud_check.sh does all of it. It
 * says nothing about Google's own servers.
 */
@RunWith(AndroidJUnit4::class)
class CloudTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val r by lazy { Robot(rule) }
    private val auth
        get() = authOrNull()!!

    private val open = ArrayList<WedLedgerDatabase>()

    @Before
    fun start() {
        assumeTrue("built for the emulators", client?.isLocal == true)
        r.clean()
        auth.signOut()
    }

    @After
    fun end() {
        auth.signOut()
        open.forEach { it.close() }
    }

    private fun address() = "wl-${UUID.randomUUID().toString().take(8)}@example.in"

    /** Opens the link of the letter that the emulator would have sent. */
    private fun openLetter(email: String) {
        val base = "http://10.0.2.2:9099/emulator/v1/projects/demo-wedledger/oobCodes"
        val l = JSONObject(URL(base).readText()).getJSONArray("oobCodes")
        val link = (0 until l.length()).map { l.getJSONObject(it) }.last { it.getString("email") == email }
        val u = URL(link.getString("oobLink").replace("127.0.0.1", "10.0.2.2").replace("localhost", "10.0.2.2"))
        (u.openConnection() as HttpURLConnection).run { assertEquals(200, responseCode) }
    }

    /** An account made without the pages, for whatever comes after it. */
    private fun person(): String {
        val email = address()
        runBlocking {
            val u = auth.createUserWithEmailAndPassword(email, WORD).await().user!!
            u.sendEmailVerification().await()
            openLetter(email)
            u.reload().await()
            u.getIdToken(true).await()
        }
        return email
    }

    private fun enter(email: String) = runBlocking { auth.signInWithEmailAndPassword(email, WORD).await().user!!.uid }

    private val uid
        get() = auth.currentUser!!.uid

    private val wedding
        get() = r.books.wedding.id

    private fun link(w: String = wedding) = runBlocking { Sync.journal.links(uid).find { it.wedding == w } }

    /** Another phone of the same account: a database and a writer of its own. */
    private inner class Second(private val w: String) {
        val db =
            Room.inMemoryDatabaseBuilder(r.app, WedLedgerDatabase::class.java)
                // The same SQLCipher as in the app: Android 12's own SQLite can't build JSON.
                .openHelperFactory(SupportOpenHelperFactory(ByteArray(32) { 7 }))
                .addCallback(Vault.ForeignKeys)
                .build()
                .also { open += it }
        val journal = Journal(db, UUID.randomUUID().toString())
        val store = CloudStore(firestoreOrNull()!!, uid, journal.device)
        val ledger = Ledger(Desk(db, com.wedledger.core.common.SystemTimeSource()))

        suspend fun link() = journal.links(uid).single()

        suspend fun fetch() {
            val l = link()
            for (op in store.page(l.project, l.revision)) journal.receive(link(), store.load(op, link().revision))
        }

        suspend fun send() {
            while (true) {
                val b = journal.next(link()) ?: return
                store.push(link(), b)
                journal.acknowledge(link(), b)
            }
        }

        suspend fun books() = Books(db.records().money(db.records().getWedding(w)!!), LocalDate.now())
    }

    private fun bill(id: String, w: String, rupees: Int) =
        NewExpense(
            Expense(
                id,
                w,
                Side.SHARED,
                "Bill $id",
                rupees.rupees,
                LocalDate.now(),
                Catalogue.categoryId(w, "decor"),
            )
        )

    private fun Outcome<String>.ok() = assertTrue("$this", this is Outcome.Done)

    @Test
    fun a_registeringThroughThePagesAndPuttingAWeddingIntoTheCloud() {
        r.wedding("Aarav", "Meera", R.string.joint, "1500000")
        r.expense("Hall", "300000", "Venue", paid = "100000")
        val email = address()
        r.go(Scr.SY01).see(r.s(R.string.sign_in_to_sync))
        r.go(Scr.A02).type(R.string.email_address, email)
        r.type(R.string.new_password, "short").type(R.string.password_again, WORD)
        r.type(R.string.new_password, WORD).tap(R.string.create_free_account)
        r.at(Scr.A04).see(email, r.s(R.string.c_not_verified))
        // Without the letter nothing goes up.
        r.go(Scr.SY01).see(r.s(R.string.verify_first_title)).hides(r.s(R.string.start_syncing))
        openLetter(email)
        r.go(Scr.A04).tap(R.string.i_opened_it).see(r.s(R.string.cloud_verified))
        r.go(Scr.SY01).see(r.s(R.string.cloud_who_can_read))
        r.tap(R.string.cloud_i_agree).tap(R.string.start_syncing)
        r.wait("synced", 60_000) { link()?.state == "synced" }
        r.see(r.s(R.string.sync_done_note))
        assertEquals(0L, link()!!.pending)
        r.picture("cloud-synced")
        val two = Second(wedding)
        runBlocking {
            two.store.restore(link()!!.project, two.journal)
            two.fetch()
            assertEquals(r.books.total, two.books().total)
            assertEquals(r.books.payments.map { it.id }, two.books().payments.map { it.id })
        }
        // What is entered now goes up by itself.
        r.expense("Lights", "20000", "Decoration")
        r.wait("sent by itself", 60_000) { link()!!.let { it.pending == 0L && it.state == "synced" } }
        runBlocking {
            two.fetch()
            assertEquals(320_000.rupees, two.books().total.actual)
        }
    }

    @Test
    fun b_changesOnTwoPhonesAreJoined() {
        person()
        r.wedding("Aarav", "Meera", R.string.joint, "1500000")
        r.expense("Hall", "300000", "Venue")
        val w = wedding
        val hall = r.books.expenses.single()
        runBlocking {
            val p = Sync.store(uid).create(w)
            Sync.journal.attach(uid, p, w, restoring = false)
            Sync.run(uid, p, manual = true)
            assertEquals("synced", link(w)!!.state)
            val two = Second(w)
            two.store.restore(p, two.journal)
            two.fetch()
            two.store.handoff(two.link())
            two.ledger.changeExpense(w, "e", two.books().expense(hall.id)!!.copy(title = "Hall and garden")).ok()
            two.ledger.addExpense(w, "f", bill("flowers", w, 40_000)).ok()
            two.send()
        }
        r.behind { ledger().changeExpense(w, "g", r.books.expense(hall.id)!!.copy(title = "Hall, two days")) }
        r.behind { ledger().addExpense(w, "h", bill("music", w, 25_000)) }
        runBlocking { Sync.run(uid, link(w)!!.project, manual = true) }
        assertEquals("conflict", link(w)!!.state)
        assertEquals("nothing was overwritten", "Hall, two days", r.books.expense(hall.id)!!.title)
        r.go(Scr.SY01).see(r.s(R.string.sync_conflict_note)).tap(R.string.look_at_conflicts).at(Scr.SY02)
        r.see("Hall, two days", r.s(R.string.keep_mine))
        r.picture("cloud-conflict")
        r.tap(R.string.join_both_sides)
        r.wait("joined", 60_000) { link(w)!!.let { it.state == "synced" && it.pending == 0L } }
        assertEquals("Hall, two days", r.books.expense(hall.id)!!.title)
        assertEquals(365_000.rupees, r.books.total.actual)
        val three = Second(w)
        runBlocking {
            three.store.restore(link(w)!!.project, three.journal)
            three.fetch()
            assertEquals(r.books.total, three.books().total)
            assertEquals("Hall, two days", three.books().expense(hall.id)!!.title)
        }
    }

    @Test
    fun c_aWeddingComesToANewPhone() {
        person()
        r.wedding("Zoya", "Kabir", R.string.bride_side, "900000")
        r.expense("Tent", "50000", "Decoration", paid = "20000")
        val w = wedding
        val before = r.books.total
        runBlocking {
            val p = Sync.store(uid).create(w)
            Sync.journal.attach(uid, p, w, restoring = false)
            Sync.run(uid, p, manual = true)
            // The new phone knows nothing yet.
            Sync.journal.detach(uid, p)
        }
        r.behind { setup().erase(w) }
        r.go(Scr.SY01).see(r.s(R.string.only_in_your_cloud)).tap(R.string.bring_here)
        r.wait("the wedding", 60_000) { runCatching { r.books.wedding.id == w }.getOrDefault(false) }
        assertEquals("Zoya & Kabir", r.books.wedding.title)
        assertEquals(before, r.books.total)
        assertEquals(Mode.BRIDE, r.books.wedding.mode)
        assertTrue(r.books.isSound)
        r.wait("follows", 30_000) { link(w)?.state in setOf("synced", "reader") }
    }

    @Test
    fun d_relativesAreInvitedWriteAndLeave() {
        val aunt = person()
        auth.signOut()
        val owner = person()
        r.wedding("Aarav", "Meera", R.string.joint, "1500000")
        val w = wedding
        runBlocking {
            val p = Sync.store(uid).create(w)
            Sync.journal.attach(uid, p, w, restoring = false)
            Sync.run(uid, p, manual = true)
        }
        val project = link(w)!!.project
        val me = uid
        val family = Family(firestoreOrNull()!!, uid, owner)
        runBlocking { family.invite(project, aunt.uppercase(), GRANT) }
        r.go(Scr.CO02).see(aunt, r.s(R.string.invited_not_joined))
        auth.signOut()
        val her = enter(aunt)
        r.go(Scr.CO02).see(r.s(R.string.invited_by, owner)).tap(R.string.join_)
        r.see(r.s(R.string.cloud_joined), owner)
        r.open(owner)
        r.see(r.s(R.string.board_of, owner)).tap(R.string.write_to_the_family)
        r.type(R.string.in_one_line, "Ten more guests from Pune").tap(R.string.send)
        r.see("Ten more guests from Pune")
        r.picture("cloud-board")
        val hers = Family(firestoreOrNull()!!, her, aunt)
        runBlocking {
            refused { hers.post(project, Area.FINANCE, Part.BRIDE, "", "Money", "") }
            refused { hers.posts(project, GRANT.copy(areas = setOf(Area.FINANCE))) }
            // The ledger itself stays closed.
            refused { firestoreOrNull()!!.collection("projects/$project/operations").limit(5).get().await() }
        }
        auth.signOut()
        enter(owner)
        r.go(Scr.CO02, project).see("Ten more guests from Pune")
        runBlocking { family.remove(project, her) }
        auth.signOut()
        enter(aunt)
        runBlocking { refused { hers.posts(project, GRANT) } }
        assertNotEquals(me, her)
    }

    @Test
    fun e_deletingTheAccountErasesTheCloudAndKeepsThePhone() {
        val email = person()
        r.wedding("Aarav", "Meera", R.string.joint, "1500000")
        r.expense("Hall", "300000", "Venue")
        val w = wedding
        val me = uid
        runBlocking {
            val p = Sync.store(uid).create(w)
            Sync.journal.attach(uid, p, w, restoring = false)
            Sync.run(uid, p, manual = true)
            Family(firestoreOrNull()!!, uid, email).run {
                invite(p, "somebody@example.in", GRANT)
                post(p, Area.EVENTS, Part.BOTH, "", "Hello", "")
            }
        }
        val project = link(w)!!.project
        r.go(Scr.A04).tap(R.string.request_account_deletion)
        r.type(R.string.current_password, WORD).tap(R.string.i_understand_not_undone)
        r.tap(R.string.delete_cloud_account, -1)
        r.wait("deleted", 60_000) { auth.currentUser == null }
        r.see(r.s(R.string.cloud_deleted))
        assertEquals("the phone keeps its wedding", 300_000.rupees, r.books.total.actual)
        assertTrue(runBlocking { Sync.journal.links(me) }.isEmpty())
        // Asked past the rules, as only an administrator can: nothing is left.
        val c =
            URL("http://10.0.2.2:8080/v1/projects/demo-wedledger/databases/(default)/documents/projects/$project")
                .openConnection() as HttpURLConnection
        c.setRequestProperty("Authorization", "Bearer owner")
        assertEquals(404, c.responseCode)
        runBlocking { assertTrue(runCatching { auth.signInWithEmailAndPassword(email, WORD).await() }.isFailure) }
    }

    @Test
    fun f_offlineEditSurvivesReconnectAndRetry() {
        person()
        r.wedding("Veena", "Nikhil", R.string.joint, "900000")
        val w = wedding
        runBlocking {
            val project = Sync.store(uid).create(w)
            Sync.journal.attach(uid, project, w, restoring = false)
            Sync.run(uid, project, manual = true)
            assertEquals("synced", link(w)!!.state)
            flightMode(true)
            try {
                r.behind { ledger().addExpense(w, "offline", bill("stage", w, 25000)) }.ok()
                Sync.run(uid, project, manual = true)
                assertEquals("offline", link(w)!!.state)
                assertEquals(25000.rupees, r.books.total.actual)
                assertTrue(
                    "${link(w)} ${Sync.journal.history(link(w)!!)}",
                    Sync.journal.pending(link(w)!!).isNotEmpty(),
                )
            } finally {
                flightMode(false)
            }
            repeat(2) { Sync.run(uid, project, manual = true) }
            assertEquals("synced", link(w)!!.state)
            val restored = Second(w)
            restored.store.restore(project, restored.journal)
            restored.fetch()
            assertEquals(1, restored.books().expenses.size)
            assertEquals(25000.rupees, restored.books().total.actual)
        }
    }

    /** Really offline: Firestore's own disableNetwork() lets transactions through. */
    private suspend fun flightMode(on: Boolean) {
        val shell = InstrumentationRegistry.getInstrumentation().uiAutomation
        ParcelFileDescriptor.AutoCloseInputStream(
                shell.executeShellCommand("cmd connectivity airplane-mode ${if (on) "enable" else "disable"}")
            )
            .use { it.readBytes() }
        withTimeout(40_000) { Sync.online.first { it != on } }
        if (!on) delay(1_000)
    }

    private suspend fun refused(f: suspend () -> Unit) {
        val e = runCatching { f() }.exceptionOrNull()
        assertTrue("$e", e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED)
    }

    private companion object {
        const val WORD = "lamp-river-seven-42"
        val GRANT = Grant(Role.GUESTS, Part.BRIDE, "", setOf(Area.GUESTS, Area.EVENTS))
    }
}
