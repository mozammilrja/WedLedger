package com.wedledger.app.cloud

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.wedledger.core.data.newId
import com.wedledger.core.localization.R
import java.util.Locale
import kotlinx.coroutines.tasks.await

/** What a relative looks after. The rules in the cloud know the same names and decide; this only explains them. */
internal enum class Role(val id: String, val label: Int, val areas: Set<Area>) {
    VIEWER("viewer", R.string.role_viewer, Area.entries.toSet()),
    CONTRIBUTOR("contributor", R.string.role_contributor, setOf(Area.EVENTS, Area.TASKS)),
    FINANCE("finance", R.string.role_finance, setOf(Area.FINANCE)),
    GROCERY("grocery", R.string.role_grocery, setOf(Area.GROCERY)),
    CATERING("catering", R.string.role_catering, setOf(Area.CATERING)),
    GUESTS("guest", R.string.role_guests, setOf(Area.GUESTS)),
    ADMIN("admin", R.string.role_admin, Area.entries.toSet());

    /** The areas in which this role may write to the family. */
    fun writes(a: Area) =
        when (this) {
            ADMIN -> true
            VIEWER -> false
            else -> a in areas
        }
}

internal enum class Area(val id: String, val label: Int) {
    EVENTS("events", R.string.ceremonies),
    TASKS("tasks", R.string.tasks),
    GUESTS("guests", R.string.guests),
    CATERING("catering", R.string.catering),
    GROCERY("grocery", R.string.groceries),
    FINANCE("finance", R.string.money),
}

internal enum class Part(val id: String, val label: Int) {
    BOTH("both", R.string.both_sides),
    GROOM("groom", R.string.grooms_side),
    BRIDE("bride", R.string.brides_side),
    OWN("own", R.string.independent),
}

/** What somebody may see: a role, one family's part or both, one ceremony or all, and some areas. */
internal data class Grant(val role: Role, val part: Part, val ceremony: String, val areas: Set<Area>) {
    fun fields() =
        mapOf("role" to role.id, "family" to part.id, "event" to ceremony, "modules" to areas.map { it.id }.sorted())
}

internal data class Relative(val uid: String, val email: String, val grant: Grant)

internal data class Invitation(
    val id: String,
    val project: String,
    val email: String,
    val from: String,
    val grant: Grant,
)

/** A ledger of somebody else in which this account takes part. */
internal data class Membership(val project: String, val from: String, val grant: Grant)

internal data class Post(
    val id: String,
    val author: String,
    val area: Area,
    val part: Part,
    val ceremony: String,
    val title: String,
    val note: String,
    val at: Long,
)

private fun DocumentSnapshot.grant(): Grant? {
    val role = Role.entries.find { it.id == getString("role") } ?: return null
    val part = Part.entries.find { it.id == getString("family") } ?: return null
    val areas = (get("modules") as? List<*>).orEmpty().mapNotNull { m -> Area.entries.find { it.id == m } }.toSet()
    return Grant(role, part, getString("event").orEmpty(), areas)
}

/**
 * Relatives and what is written to them. They never get the ledger itself: its rows can be read by the owner alone.
 * What is meant for them is posted, in an area and for a family, and the rules show each person only what fits their
 * grant.
 */
internal class Family(private val store: FirebaseFirestore, private val uid: String, email: String) {
    private val typed = email
    private val own = email.lowercase(Locale.ROOT)

    private fun project(p: String) = store.collection("projects").document(p)

    private suspend fun Query.now() = get(Source.SERVER).await().documents

    suspend fun invite(p: String, email: String, g: Grant) {
        checkAccount(uid)
        val fields =
            g.fields() + mapOf("email" to email.trim().lowercase(Locale.ROOT), "from" to typed, "at" to stamp())
        project(p).collection("invites").document(newId()).set(fields).await()
    }

    suspend fun invitations(p: String): List<Invitation> {
        checkAccount(uid)
        return project(p).collection("invites").limit(50).now().mapNotNull { it.invitation() }
    }

    /** Invitations written to the address of this account. */
    suspend fun offers(): List<Invitation> {
        checkAccount(uid)
        return store.collectionGroup("invites").whereEqualTo("email", own).limit(50).now().mapNotNull {
            it.invitation()
        }
    }

    private fun DocumentSnapshot.invitation(): Invitation? {
        val p = reference.parent.parent?.id ?: return null
        return Invitation(id, p, getString("email").orEmpty(), getString("from").orEmpty(), grant() ?: return null)
    }

    /** For the owner a withdrawal, for the invited person a refusal. */
    suspend fun drop(i: Invitation) {
        checkAccount(uid)
        project(i.project).collection("invites").document(i.id).delete().await()
    }

    suspend fun accept(i: Invitation) {
        checkAccount(uid)
        val p = project(i.project)
        val fields =
            i.grant.fields() +
                mapOf("uid" to uid, "email" to i.email, "from" to i.from, "invite" to i.id, "updatedAt" to stamp())
        store
            .runBatch { b ->
                b.set(p.collection("members").document(uid), fields)
                b.delete(p.collection("invites").document(i.id))
            }
            .await()
    }

    suspend fun relatives(p: String): List<Relative> {
        checkAccount(uid)
        return project(p).collection("members").limit(200).now().mapNotNull { d ->
            d.grant()?.let { Relative(d.id, d.getString("email") ?: d.id, it) }
        }
    }

    suspend fun change(p: String, r: Relative, g: Grant) {
        checkAccount(uid)
        project(p).collection("members").document(r.uid).update(g.fields() + ("updatedAt" to stamp())).await()
    }

    /** Takes effect at once, also for what this person has seen before: nothing is kept in the app. */
    suspend fun remove(p: String, person: String) {
        checkAccount(uid)
        project(p).collection("members").document(person).delete().await()
    }

    suspend fun memberships(): List<Membership> {
        checkAccount(uid)
        return store.collectionGroup("members").whereEqualTo("uid", uid).limit(50).now().mapNotNull { d ->
            val p = d.reference.parent.parent?.id ?: return@mapNotNull null
            d.grant()?.let { Membership(p, d.getString("from").orEmpty(), it) }
        }
    }

    /** The latest posts. A query must not ask for more than the rules allow, so there is one for each area. */
    suspend fun posts(p: String, g: Grant?): List<Post> {
        checkAccount(uid)
        val all = project(p).collection("shared")
        val asked =
            if (g == null) listOf(all.orderBy("at", Query.Direction.DESCENDING))
            else
                g.areas.map { a ->
                    var q: Query = all.whereEqualTo("module", a.id)
                    if (g.part != Part.BOTH) q = q.whereEqualTo("family", g.part.id)
                    if (g.ceremony.isNotEmpty()) q = q.whereEqualTo("event", g.ceremony)
                    q.orderBy("at", Query.Direction.DESCENDING)
                }
        return asked
            .flatMap { it.limit(30).now() }
            .mapNotNull { d ->
                Post(
                    d.id,
                    d.getString("author").orEmpty(),
                    Area.entries.find { it.id == d.getString("module") } ?: return@mapNotNull null,
                    Part.entries.find { it.id == d.getString("family") } ?: return@mapNotNull null,
                    d.getString("event").orEmpty(),
                    d.getString("title").orEmpty(),
                    d.getString("note").orEmpty(),
                    d.getTimestamp("at")?.toDate()?.time ?: 0,
                )
            }
            .sortedByDescending { it.at }
            .take(60)
    }

    suspend fun post(p: String, a: Area, part: Part, ceremony: String, title: String, note: String) {
        checkAccount(uid)
        val fields =
            mapOf(
                "author" to uid,
                "module" to a.id,
                "family" to part.id,
                "event" to ceremony,
                "title" to title.trim().take(160),
                "note" to note.trim().take(1_000),
                "at" to stamp(),
            )
        project(p).collection("shared").document(newId()).set(fields).await()
    }

    suspend fun unpost(p: String, id: String) {
        checkAccount(uid)
        project(p).collection("shared").document(id).delete().await()
    }
}
