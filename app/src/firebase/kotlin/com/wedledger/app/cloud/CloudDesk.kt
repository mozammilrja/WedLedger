package com.wedledger.app.cloud

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.firebase.auth.AuthCredential
import com.wedledger.app.BuildConfig
import com.wedledger.core.model.Money
import com.wedledger.core.ui.Standing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/** A ledger of this account in the cloud. Its name isn't known there without opening it, only when it was changed. */
internal data class CloudCopy(val project: String, val wedding: String, val changed: Long, val revision: Long)

/** One side of a record that was changed twice. */
internal data class Version(val gone: Boolean, val title: String, val amount: Money?, val at: Long?) {
    companion object {
        fun of(d: Delta?): Version {
            val x = d?.data ?: return Version(true, "", null, null)
            fun text(vararg k: String) = k.firstNotNullOfOrNull { n -> (x[n] as? String)?.takeIf { it.isNotBlank() } }
            fun number(vararg k: String) = k.firstNotNullOfOrNull { x[it] as? Long }
            return Version(
                false,
                text("title", "name", "payee", "person", "item", "reference").orEmpty(),
                number("amount", "agreed", "value", "price", "estimate", "budget")?.let(::Money),
                number("updatedAt", "createdAt", "at")?.takeIf { it > 0 },
            )
        }
    }
}

internal data class Clash(val key: RowKey, val here: Version, val there: Version) {
    val title
        get() = here.title.ifEmpty { there.title }
}

/** Everything the pages of the cloud show. A null list hasn't been asked for yet. */
internal data class CloudState(
    /** Whether this build knows a Firebase project at all. */
    val there: Boolean = false,
    val google: Boolean = false,
    val user: AccountIdentity? = null,
    val busy: Boolean = false,
    val feedback: Feedback? = null,
    val online: Boolean = true,
    val running: Boolean = false,
    val settings: CloudSettings = CloudSettings(),
    val outdated: Boolean = false,
    val links: List<Link> = emptyList(),
    val waiting: Map<String, List<Pair<String, Long>>> = emptyMap(),
    val log: Map<String, List<Passed>> = emptyMap(),
    val copies: List<CloudCopy>? = null,
    val clashes: List<Clash>? = null,
    val relatives: List<Relative>? = null,
    val invitations: List<Invitation>? = null,
    val offers: List<Invitation>? = null,
    val memberships: List<Membership>? = null,
    val posts: List<Post>? = null,
) {
    val signedIn
        get() = user?.verified == true

    fun link(wedding: String?) = links.find { it.wedding == wedding }
}

internal fun Link.standing() =
    when (state) {
        "synced",
        "reader" -> if (pending > 0) Standing.WAITING else Standing.SYNCED
        "conflict",
        "review",
        "denied",
        "auth" -> Standing.TROUBLE
        else -> Standing.WAITING
    }

/** What the pages can do. Tests that draw them put their own in place of the cloud. */
internal interface CloudDesk {
    val state: StateFlow<CloudState>

    fun account(
        action: AccountAction,
        context: Context,
        language: String,
        email: String = "",
        password: String = "",
        replacement: String = "",
        pickGoogle: suspend () -> AuthCredential,
    )

    fun dismiss()

    /**
     * Asks the cloud once for what a page needs. Nothing listens all the time: every answer costs a part of the quota.
     */
    fun look(wedding: String?, what: Look)

    fun start(wedding: String)

    fun sync(l: Link)

    fun stop(l: Link, alsoInCloud: Boolean)

    fun restore(c: CloudCopy, then: (String) -> Unit)

    fun writeHere(l: Link)

    fun settle(l: Link, mine: Set<RowKey>)

    fun takeCloud(l: Link)

    fun invite(l: Link, email: String, g: Grant, then: () -> Unit)

    fun drop(i: Invitation)

    fun change(l: Link, r: Relative, g: Grant)

    fun remove(l: Link, r: Relative)

    fun accept(i: Invitation)

    fun leave(m: Membership)

    fun board(project: String, g: Grant?)

    fun post(project: String, g: Grant?, a: Area, part: Part, title: String, note: String, then: () -> Unit)

    fun unpost(project: String, g: Grant?, p: Post)
}

internal enum class Look {
    COPIES,
    CLASHES,
    FAMILY,
    OFFERS,
}

internal val LocalCloudDesk = staticCompositionLocalOf<CloudDesk?> { null }

@Composable internal fun desk(): CloudDesk = LocalCloudDesk.current ?: viewModel<LiveDesk>()

internal class LiveDesk : ViewModel(), CloudDesk {
    private val accounts = Accounts(viewModelScope)
    private val all =
        MutableStateFlow(
            CloudState(there = client != null, google = client?.isLocal == false, user = accounts.ui.value.user)
        )
    override val state: StateFlow<CloudState> = all
    private var working = false
    /** Questions that came while something else was being done. They are asked afterwards, each of them once. */
    private val later = LinkedHashMap<String, () -> Unit>()

    init {
        viewModelScope.launch {
            var last: String? = accounts.ui.value.user?.uid
            accounts.ui.collect { a ->
                // Nothing of one account may be left on the page when another one signs in.
                if (a.user?.uid != last) later.clear()
                if (a.user?.uid != last)
                    all.value = CloudState(client != null, client?.isLocal == false, online = all.value.online)
                last = a.user?.uid
                all.update { it.copy(user = a.user, busy = a.busy || working, feedback = a.feedback) }
                refresh()
                next()
            }
        }
        if (client != null) {
            viewModelScope.launch {
                combine(Sync.online, Sync.running, cloudSettings) { o, r, s -> Triple(o, r, s) }
                    .collect { (o, r, s) ->
                        all.update {
                            it.copy(
                                online = o,
                                running = r,
                                settings = s,
                                outdated = s.minimumVersionCode > BuildConfig.VERSION_CODE,
                            )
                        }
                    }
            }
            viewModelScope.launch { Sync.updates.collect { refresh() } }
        }
    }

    override fun onCleared() = accounts.close()

    private suspend fun refresh() {
        val uid = all.value.user?.uid ?: return
        val links = Sync.journal.links(uid)
        val waiting = links.associate { it.project to Sync.journal.pending(it) }
        val log = links.associate { it.project to Sync.journal.history(it) }
        all.update { if (it.user?.uid == uid) it.copy(links = links, waiting = waiting, log = log) else it }
    }

    override fun account(
        action: AccountAction,
        context: Context,
        language: String,
        email: String,
        password: String,
        replacement: String,
        pickGoogle: suspend () -> AuthCredential,
    ) = accounts.perform(action, context, language, email, password, replacement, pickGoogle)

    override fun dismiss() {
        accounts.dismissNotice()
        all.update { it.copy(feedback = null) }
    }

    private fun next() {
        if (all.value.busy) return
        val key = later.keys.firstOrNull() ?: return
        later.remove(key)?.invoke()
    }

    /** Runs [ask] now or as soon as the desk is free. */
    private fun ask(key: String, ask: () -> Unit) {
        if (all.value.busy) later[key] = ask else ask()
    }

    private fun work(done: Feedback? = null, then: () -> Unit = {}, job: suspend (String) -> Unit) {
        val uid = all.value.user?.uid
        if (uid == null || all.value.busy || client == null) return
        working = true
        all.update { it.copy(busy = true, feedback = null) }
        viewModelScope.launch {
            val result =
                try {
                    withTimeout(100_000) { job(uid) }
                    done
                } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                    Feedback.OFFLINE
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Unfinished) {
                    Feedback.BUSY
                } catch (e: UnsafeRecord) {
                    Feedback.UNSOUND
                } catch (e: Exception) {
                    when (retry(e, 0).label) {
                        "conflict" -> Feedback.CONFLICT
                        "review" -> Feedback.UNSOUND
                        "quota" -> Feedback.QUOTA
                        "denied" -> Feedback.DENIED
                        "auth" -> Feedback.EXPIRED
                        "offline" -> Feedback.OFFLINE
                        else -> Feedback.ERROR
                    }
                }
            working = false
            all.update { if (it.user?.uid == uid) it.copy(busy = false, feedback = result) else it.copy(busy = false) }
            refresh()
            if (result?.problem != true) then()
            next()
        }
    }

    private fun family(uid: String) = Family(checkNotNull(firestoreOrNull()), uid, all.value.user?.email.orEmpty())

    override fun look(wedding: String?, what: Look) = ask("$what $wedding") { answer(wedding, what) }

    private fun answer(wedding: String?, what: Look) {
        if (!all.value.signedIn) return
        val before = all.value.feedback
        // What was just said stays on the page while it is brought up to date.
        work(before) { uid ->
            val l = Sync.journal.links(uid).find { it.wedding == wedding }
            when (what) {
                Look.COPIES -> {
                    val here = Sync.journal.links(uid).map { it.project }
                    val found =
                        Sync.store(uid)
                            .owned()
                            .filter { it.id !in here && it.getBoolean("deleting") == false }
                            .map {
                                CloudCopy(
                                    it.id,
                                    it.id.substringAfterLast('_'),
                                    it.getTimestamp("updatedAt")?.toDate()?.time ?: 0,
                                    it.getLong("revision") ?: 0,
                                )
                            }
                    all.update { s -> s.copy(copies = found.filter { it.revision > 0 }) }
                }
                Look.CLASHES ->
                    if (l != null) {
                        val c = Sync.compare(l)
                        val list = c.clashes.map { Clash(it, Version.of(c.here[it]), Version.of(c.there[it])) }
                        all.update { it.copy(clashes = list) }
                    }
                Look.FAMILY ->
                    if (l != null) {
                        val f = family(uid)
                        val people = f.relatives(l.project)
                        val asked = f.invitations(l.project)
                        all.update { it.copy(relatives = people, invitations = asked) }
                    }
                Look.OFFERS -> {
                    val f = family(uid)
                    val offers = f.offers()
                    val member = f.memberships()
                    all.update { it.copy(offers = offers, memberships = member) }
                }
            }
        }
    }

    override fun start(wedding: String) = work { uid ->
        val p = Sync.store(uid).create(wedding)
        Sync.journal.attach(uid, p, wedding, restoring = false)
        Sync.run(uid, p, manual = true)
    }

    override fun sync(l: Link) = work { uid ->
        Sync.run(uid, l.project, manual = true)
        all.update { it.copy(clashes = null) }
    }

    override fun stop(l: Link, alsoInCloud: Boolean) =
        work(Feedback.DETACHED) { uid ->
            Sync.mutex.lock()
            try {
                if (alsoInCloud) Sync.store(uid).remove(l.project)
                Sync.journal.detach(uid, l.project)
            } finally {
                Sync.mutex.unlock()
            }
        }

    override fun restore(c: CloudCopy, then: (String) -> Unit) =
        work(Feedback.RESTORED, { then(c.wedding) }) { uid ->
            Sync.store(uid).restore(c.project, Sync.journal)
            Sync.run(uid, c.project, manual = true)
            // A large wedding comes in several parts.
            repeat(40) {
                val l = Sync.journal.links(uid).first { it.project == c.project }
                if (l.state == "synced" || l.state == "reader") return@work
                if (l.state != "pending") throw UnsafeRecord()
                Sync.run(uid, c.project, manual = true)
            }
        }

    override fun writeHere(l: Link) = work { Sync.writeHere(l) }

    override fun settle(l: Link, mine: Set<RowKey>) =
        work(Feedback.SETTLED) {
            Sync.settle(Sync.compare(l), mine)
            all.update { it.copy(clashes = null) }
        }

    override fun takeCloud(l: Link) =
        work(Feedback.SETTLED) {
            Sync.takeCloud(l)
            all.update { it.copy(clashes = null) }
        }

    private suspend fun people(uid: String, l: Link) {
        val f = family(uid)
        val people = f.relatives(l.project)
        val asked = f.invitations(l.project)
        all.update { it.copy(relatives = people, invitations = asked) }
    }

    override fun invite(l: Link, email: String, g: Grant, then: () -> Unit) =
        work(Feedback.SENT, then) { uid ->
            family(uid).invite(l.project, email, g)
            people(uid, l)
        }

    override fun drop(i: Invitation) =
        work(Feedback.WITHDRAWN) { uid ->
            family(uid).drop(i)
            all.update { s ->
                s.copy(
                    invitations = s.invitations?.filterNot { it.id == i.id },
                    offers = s.offers?.filterNot { it.id == i.id },
                )
            }
        }

    override fun change(l: Link, r: Relative, g: Grant) =
        work(Feedback.ROLE_CHANGED) { uid ->
            family(uid).change(l.project, r, g)
            people(uid, l)
        }

    override fun remove(l: Link, r: Relative) =
        work(Feedback.REMOVED) { uid ->
            family(uid).remove(l.project, r.uid)
            people(uid, l)
        }

    override fun accept(i: Invitation) =
        work(Feedback.JOINED) { uid ->
            val f = family(uid)
            f.accept(i)
            val offers = f.offers()
            val member = f.memberships()
            all.update { it.copy(offers = offers, memberships = member) }
        }

    override fun leave(m: Membership) =
        work(Feedback.LEFT) { uid ->
            family(uid).remove(m.project, uid)
            all.update { s ->
                s.copy(memberships = s.memberships?.filterNot { it.project == m.project }, posts = null)
            }
        }

    override fun board(project: String, g: Grant?) =
        ask("board") {
            work(all.value.feedback) { uid ->
                val l = family(uid).posts(project, g)
                all.update { it.copy(posts = l) }
            }
        }

    override fun post(
        project: String,
        g: Grant?,
        a: Area,
        part: Part,
        title: String,
        note: String,
        then: () -> Unit,
    ) =
        work(Feedback.POSTED, then) { uid ->
            val f = family(uid)
            f.post(project, a, part, g?.ceremony.orEmpty(), title, note)
            val l = f.posts(project, g)
            all.update { it.copy(posts = l) }
        }

    override fun unpost(project: String, g: Grant?, p: Post) = work { uid ->
        val f = family(uid)
        f.unpost(project, p.id)
        val l = f.posts(project, g)
        all.update { it.copy(posts = l) }
    }
}
