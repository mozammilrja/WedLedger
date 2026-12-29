package com.wedledger.app.cloud

import com.google.firebase.firestore.*
import java.util.Locale
import kotlinx.coroutines.tasks.await

internal fun stamp() = FieldValue.serverTimestamp()

internal fun checkAccount(uid: String) {
    val user = authOrNull()?.currentUser
    if (user?.uid != uid || !user.isEmailVerified) throw SessionRequired()
}

internal class SessionRequired : Exception()

/** Another phone is just sending. What is there now would be half of a change. */
internal class Unfinished : Exception()

internal class CloudStore(private val store: FirebaseFirestore, val uid: String, val writer: String) {
    fun ref(pid: String) = store.collection("projects").document(pid)

    suspend fun create(wedding: String): String {
        checkAccount(uid)
        val pid = uid + "_" + java.util.UUID.fromString(wedding).toString()
        store
            .runTransaction { tx ->
                checkAccount(uid)
                val existing = tx.get(ref(pid))
                if (existing.exists()) {
                    if (
                        existing.getLong("revision") == 0L &&
                            existing.getString("writer") == writer &&
                            existing.getBoolean("deleting") == false
                    )
                        return@runTransaction
                    throw Diverged()
                }
                tx.set(store.collection("users").document(uid), mapOf("uid" to uid, "updatedAt" to stamp()))
                tx.set(
                    ref(pid),
                    mapOf(
                        "owner" to uid,
                        "writer" to writer,
                        "revision" to 0L,
                        "complete" to true,
                        "last" to "",
                        "deleting" to false,
                        "updatedAt" to stamp(),
                    ),
                )
                Unit
            }
            .await()
        return pid
    }

    suspend fun owned(after: DocumentSnapshot? = null): List<DocumentSnapshot> {
        checkAccount(uid)
        val q = store.collection("projects").whereEqualTo("owner", uid).orderBy(FieldPath.documentId()).limit(50)
        return (after?.let { q.startAfter(it) } ?: q).get(Source.SERVER).await().documents
    }

    suspend fun head(p: String): DocumentSnapshot {
        checkAccount(uid)
        return ref(p).get(Source.SERVER).await().also { validate(it) }
    }

    private fun validate(h: DocumentSnapshot) {
        if (!h.exists() || h.getString("owner") != uid || h.getBoolean("deleting") != false) throw SessionRequired()
    }

    suspend fun handoff(l: Link) {
        checkAccount(uid)
        store
            .runTransaction { tx ->
                val project = ref(l.project)
                val h = tx.get(project)
                validate(h)
                if (h.getLong("revision") != l.revision || h.getBoolean("complete") != true) throw Diverged()
                if (h.getString("writer") != writer)
                    tx.update(project, mapOf("writer" to writer, "updatedAt" to stamp()))
            }
            .await()
    }

    suspend fun push(l: Link, b: Batch) {
        checkAccount(uid)
        val project = ref(l.project)
        val op = project.collection("operations").document(b.id)
        store
            .runTransaction { tx ->
                checkAccount(uid)
                val h = tx.get(project)
                validate(h)
                if (h.getLong("revision") != b.base) {
                    val previous = tx.get(op)
                    if (
                        previous.getString("writer") == writer &&
                            previous.getLong("base") == b.base &&
                            previous.getLong("count") == b.rows.size.toLong() &&
                            previous.getBoolean("complete") == b.complete
                    )
                        return@runTransaction
                    throw Diverged()
                }
                if (h.getString("writer") != writer) throw Diverged()
                tx.set(
                    op,
                    mapOf(
                        "author" to uid,
                        "writer" to writer,
                        "base" to b.base,
                        "revision" to b.base + 1,
                        "count" to b.rows.size,
                        "complete" to b.complete,
                        "at" to stamp(),
                    ),
                )
                tx.update(
                    project,
                    mapOf("last" to b.id, "revision" to b.base + 1, "complete" to b.complete, "updatedAt" to stamp()),
                )
                b.rows.forEachIndexed { index, row ->
                    tx.set(op.collection("rows").document(index.toString()), row.fields())
                }
            }
            .await()
    }

    suspend fun page(p: String, revision: Long) =
        ref(p)
            .collection("operations")
            .orderBy("revision")
            .startAfter(revision)
            .limit(12)
            .get(Source.SERVER)
            .await()
            .documents

    suspend fun load(op: DocumentSnapshot, base: Long): Batch {
        checkAccount(uid)
        if (op.getLong("base") != base || op.getLong("revision") != base + 1 || op.getString("author") != uid)
            throw Diverged()
        val rows = op.reference.collection("rows").limit(200).get(Source.SERVER).await().documents
        if (rows.isEmpty() || rows.size.toLong() != op.getLong("count")) throw UnsafeRecord()
        val deltas =
            rows
                .sortedBy { it.id.toInt() }
                .mapIndexed { i, r ->
                    if (r.id != i.toString()) throw UnsafeRecord()
                    @Suppress("UNCHECKED_CAST")
                    Delta(
                        r.getString("table")!!,
                        r.getString("key")!!,
                        if (r.getBoolean("deleted") == true) null else r.get("data") as Map<String, Any?>,
                    )
                }
        return Batch(op.id, base, op.getBoolean("complete")!!, deltas)
    }

    suspend fun restore(p: String, journal: Journal) {
        head(p)
        val op = page(p, 0).firstOrNull() ?: throw Diverged()
        val first = load(op, 0)
        val w = first.rows.first()
        if (w.table != "weddings" || w.data == null) throw UnsafeRecord()
        checkAccount(uid)
        journal.attach(uid, p, w.key, true)
        journal.receive(journal.links(uid).first { it.project == p }, first)
    }

    /** Every change since [revision], oldest first, up to a point where the books were complete. */
    suspend fun since(p: String, revision: Long): Pair<Long, List<Delta>> {
        val target = head(p).getLong("revision")!!
        if (target < revision) throw Diverged()
        val all = ArrayList<Delta>()
        var at = revision
        var complete = true
        while (at < target) {
            val ops = page(p, at)
            if (ops.isEmpty()) throw Diverged()
            for (op in ops) {
                val b = load(op, at)
                all += b.rows
                at++
                complete = b.complete
            }
        }
        if (!complete) throw Unfinished()
        return at to all
    }

    private suspend fun purge(query: Query) {
        while (true) {
            checkAccount(uid)
            val docs = query.limit(50).get(Source.SERVER).await().documents
            if (docs.isEmpty()) return
            store.runBatch { batch -> docs.forEach { batch.delete(it.reference) } }.await()
        }
    }

    suspend fun remove(p: String) {
        checkAccount(uid)
        val root = ref(p)
        val h = root.get(Source.SERVER).await()
        if (!h.exists()) return
        require(h.getString("owner") == uid)
        if (h.getBoolean("deleting") != true) root.update(mapOf("deleting" to true, "updatedAt" to stamp())).await()
        for (name in listOf("invites", "members", "shared")) purge(root.collection(name))
        while (true) {
            val ops = root.collection("operations").limit(30).get(Source.SERVER).await().documents
            if (ops.isEmpty()) break
            for (op in ops) {
                purge(op.reference.collection("rows"))
                op.reference.delete().await()
            }
        }
        checkAccount(uid)
        root.delete().await()
    }

    suspend fun removeAccount() {
        while (true) {
            val projects = owned()
            if (projects.isEmpty()) break
            projects.forEach { remove(it.id) }
        }
        val user = store.collection("users").document(uid)
        purge(user.collection("joined"))
        authOrNull()?.currentUser?.email?.lowercase(Locale.ROOT)?.let {
            purge(store.collectionGroup("invites").whereEqualTo("email", it))
        }
        purge(store.collectionGroup("shared").whereEqualTo("author", uid))
        purge(store.collectionGroup("members").whereEqualTo("uid", uid))
        checkAccount(uid)
        user.delete().await()
    }
}
