package com.oursecretnotes.app.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom

/** A problem we can explain to the person in plain words. */
class FriendlyException(message: String) : Exception(message)

data class PairInfo(
    val id: String,
    val members: List<String>,
    val status: String,               // "pending", "active" or "unlinked"
    val confirmed: Map<String, Boolean>,
    val names: Map<String, String>,
) {
    fun otherThan(uid: String): String? = members.firstOrNull { it != uid }
}

/**
 * How pairing works (no accounts):
 *  - Each phone saves its random code in codes/{CODE} = { uid }.
 *  - Phone A types B's code: A looks up B's private ID and creates pairs/{idA_idB}
 *    as "pending", confirmed by A.
 *  - Phone B types A's code: B confirms, and the pair becomes "active".
 *  - Once active, both phones delete their codes, so nobody else can start a pairing with them.
 * The security rules (firestore.rules) check every one of these steps on the server.
 */
object PairingRepository {
    private val db get() = FirebaseFirestore.getInstance()
    const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" // no 0/O or 1/I to avoid mix-ups
    private val random = SecureRandom()

    fun normalize(raw: String): String = raw.uppercase().filter { it in ALPHABET }

    private fun randomCode() = buildString { repeat(6) { append(ALPHABET[random.nextInt(ALPHABET.length)]) } }

    /** Makes sure this phone has a code saved on the server, and returns it. */
    suspend fun ensureMyCode(prefs: Prefs, uid: String): String {
        prefs.myCode?.let { existing ->
            val snap = try {
                db.collection("codes").document(existing).get(Source.SERVER).await()
            } catch (e: Exception) {
                return existing // offline: trust what we saved
            }
            if (snap.exists() && snap.getString("uid") == uid) return existing
        }
        repeat(10) {
            val code = randomCode()
            try {
                db.collection("codes").document(code)
                    .set(mapOf("uid" to uid, "createdAt" to FieldValue.serverTimestamp()))
                    .await()
                prefs.myCode = code
                return code
            } catch (e: FirebaseFirestoreException) {
                // Code already taken by another phone (the rules refuse overwriting). Try another.
                if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e
            }
        }
        throw FriendlyException("Couldn't make a code. Check the internet and try again.")
    }

    /** Called when the person types the other phone's code. Returns the new pair status. */
    suspend fun enterPartnerCode(prefs: Prefs, uid: String, raw: String): String {
        val code = normalize(raw)
        if (code.length != 6) throw FriendlyException("Codes have 6 letters/numbers.")
        if (code == prefs.myCode) throw FriendlyException("That's your own code. Type the other phone's code 🙂")
        val nick = prefs.nickname ?: "?"

        val codeSnap = try {
            db.collection("codes").document(code).get(Source.SERVER).await()
        } catch (e: Exception) {
            throw FriendlyException("You need internet to pair. Try again when you're online.")
        }
        val other = codeSnap.getString("uid")
            ?: throw FriendlyException("No phone has that code. Check the letters and try again.")
        if (other == uid) throw FriendlyException("That's your own code. Type the other phone's code 🙂")

        val members = listOf(uid, other).sorted()
        val pairId = members.joinToString("_")
        val ref = db.collection("pairs").document(pairId)

        return db.runTransaction { tx ->
            val cur = tx.get(ref)
            val status = cur.getString("status")
            if (!cur.exists() || status == "unlinked") {
                tx.set(
                    ref, mapOf(
                        "members" to members,
                        "status" to "pending",
                        "confirmed" to mapOf(uid to true),
                        "names" to mapOf(uid to nick),
                        "proof" to mapOf(uid to code),
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                )
                "pending"
            } else if (status == "pending" && cur.getBoolean("confirmed.$uid") != true) {
                tx.update(
                    ref, mapOf(
                        "confirmed.$uid" to true,
                        "names.$uid" to nick,
                        "proof.$uid" to code,
                        "status" to "active",
                    )
                )
                "active"
            } else {
                status ?: "pending"
            }
        }.await()
    }

    /** Live list of every pair document this phone is part of. */
    fun observeMyPairs(uid: String): Flow<List<PairInfo>> = callbackFlow {
        val reg = db.collection("pairs").whereArrayContains("members", uid)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                val list = snap.documents.map { d ->
                    @Suppress("UNCHECKED_CAST")
                    PairInfo(
                        id = d.id,
                        members = (d.get("members") as? List<String>).orEmpty(),
                        status = d.getString("status") ?: "pending",
                        confirmed = (d.get("confirmed") as? Map<String, Boolean>).orEmpty(),
                        names = (d.get("names") as? Map<String, String>).orEmpty(),
                    )
                }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    /** Pair is now active: remember it and retire our code so nobody else can use it. */
    suspend fun onPaired(prefs: Prefs, uid: String, pair: PairInfo) {
        prefs.pairId = pair.id
        prefs.partnerUid = pair.otherThan(uid)
        prefs.myCode?.let { code ->
            runCatching { db.collection("codes").document(code).delete().await() }
        }
        prefs.myCode = null
    }

    suspend fun rename(pairId: String, uid: String, nickname: String) {
        db.collection("pairs").document(pairId).update("names.$uid", nickname).await()
    }

    /** Deletes everything we shared, then marks the pair as unlinked. */
    suspend fun unlink(pairId: String) {
        val items = db.collection("pairs").document(pairId).collection("items")
        try {
            val all = items.get(Source.SERVER).await()
            all.documents.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
        } catch (e: Exception) {
            throw FriendlyException("You need internet to unlink. Try again when you're online.")
        }
        db.collection("pairs").document(pairId).update("status", "unlinked").await()
    }
}
