package com.alisttracker.data

import android.app.Activity
import android.app.Application
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.alisttracker.MonthWidget
import com.alisttracker.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.Firebase
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.math.BigDecimal
import java.security.MessageDigest

/** Who is signed in, and "Sign in with Google" (email and password are in EmailAuth.kt). Each account has its own private data on every phone it is signed in to. */
object Auth {
    private suspend fun googleCredential(activity: Activity, autoSelect: Boolean): com.google.firebase.auth.AuthCredential {
        val option = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            // default_web_client_id is generated from google-services.json by the Google Services plugin
            .setServerClientId(activity.getString(R.string.default_web_client_id))
            .setAutoSelectEnabled(autoSelect)
            .build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = CredentialManager.create(activity).getCredential(activity, request).credential
        if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
            error("Unexpected sign-in response")
        return GoogleAuthProvider.getCredential(GoogleIdTokenCredential.createFrom(credential.data).idToken, null)
    }

    suspend fun signIn(activity: Activity): Result<FirebaseUser> = runCatching {
        Firebase.auth.signInWithCredential(googleCredential(activity, autoSelect = true)).await().user ?: error("Sign-in failed")
    }

    /** True when the person simply closed the account picker; nothing to report. */
    fun cancelled(t: Throwable): Boolean = t is GetCredentialCancellationException

    /** A friendly message plus a short code, so a screenshot of the sign-in screen tells what went wrong. */
    fun describeFailure(t: Throwable): Pair<String, String> {
        val number = Regex("""\[(\d+)]""").find(t.message ?: "")?.groupValues?.get(1)
        val generic = "Couldn’t sign in. Check your connection and try again."
        val (msg, code) = when (t) {
            is NoCredentialException -> "No Google account found on this phone. Add one in your phone’s Settings, then try again." to "no-account"
            is GetCredentialException -> generic to t.type.substringAfterLast('.').removePrefix("TYPE_").lowercase().ifBlank { "credential" }
            is FirebaseNetworkException -> "No internet connection. Check it and try again." to "network"
            is FirebaseAuthException -> generic to t.errorCode.lowercase()
            else -> generic to "other"
        }
        return msg to (if (number != null) "$code-$number" else code)
    }

    suspend fun signOut(context: Context) {
        Firebase.auth.signOut()
        runCatching { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) }
    }

    fun hasPassword(u: FirebaseUser?): Boolean = u?.providerData.orEmpty().any { it.providerId == EmailAuthProvider.PROVIDER_ID }

    /** How this person signs in, for Settings. */
    fun signInLabel(u: FirebaseUser?): String = if (hasPassword(u)) "Signed in with email" else "Signed in with Google"

    /**
     * The person, once the app may open for them. Someone who signed up with an email has to confirm it first, so
     * movies can't end up in an account under a mistyped address.
     */
    fun ready(u: FirebaseUser?): FirebaseUser? = u?.takeIf { it.isEmailVerified || !hasPassword(it) }

    private val refreshed = MutableSharedFlow<Unit>()

    /** Firebase doesn't announce a newly confirmed email by itself, so [EmailAuth.checkConfirmed] calls this. */
    suspend fun refresh() = refreshed.emit(Unit)

    private val account: Flow<FirebaseUser?> = merge(callbackFlow {
        val l = com.google.firebase.auth.FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
        Firebase.auth.addAuthStateListener(l)
        awaitClose { Firebase.auth.removeAuthStateListener(l) }
    }, refreshed.map { Firebase.auth.currentUser })

    /** The signed-in person (or null), updating whenever they sign in or out. */
    val user: Flow<FirebaseUser?> = account.map { ready(it) }

    /** The address still waiting to be confirmed, or null. */
    val unconfirmed: Flow<String?> = account.map { unconfirmedEmail(it) }
    fun unconfirmedEmail(u: FirebaseUser? = Firebase.auth.currentUser): String? = if (u != null && ready(u) == null) u.email.orEmpty() else null

    /** Confirms it's really the owner before the account is deleted: their password, or their Google account. */
    suspend fun confirmOwner(activity: Activity, password: String): Result<Unit> = runCatching {
        val u = Firebase.auth.currentUser ?: error("Not signed in")
        val credential = if (hasPassword(u)) EmailAuthProvider.getCredential(u.email.orEmpty(), password)
            else googleCredential(activity, autoSelect = false)
        u.reauthenticate(credential).await()
    }

    /** Removes the sign-in itself. The account's movies are deleted first, by [CloudSync.deleteCloudData]. */
    suspend fun deleteAccount(): Result<Unit> = runCatching { Firebase.auth.currentUser?.delete()?.await() }
}

/**
 * Keeps the phone's database (which every screen reads) in step with the person's cloud copy (Firestore).
 *
 *  - Every visit has a stable id, so the same visit on two phones is one visit.
 *  - Changes made on this phone are sent up shortly after you make them; changes made on another phone arrive on their own.
 *  - Firestore also keeps a copy on the phone, so the app works offline and catches up when it is back online.
 *  - If the same item was changed on two phones at once, the phone that changed it last wins.
 *  - A safety check holds back a delete that would remove most of your data in one go.
 */
class CloudSync(
    private val app: Application,
    private val dao: AppDao,
    private val scope: CoroutineScope,
    private val onPrefsApplied: () -> Unit,
    private val onFirstSync: suspend () -> Unit,
) {
    val status = MutableStateFlow("Not signed in")

    private val db = Firebase.firestore
    private val store = app.getSharedPreferences("cloud", Context.MODE_PRIVATE)
    private val settings = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val mutex = Mutex()
    private val poke = Channel<Unit>(Channel.CONFLATED)
    private var uid: String? = null
    private var regs: List<ListenerRegistration> = emptyList()
    private var job: Job? = null
    private var snaps: Map<String, MutableMap<String, String>> = emptyMap()

    // ---------------- what is synced ----------------

    /** One synced list: a name in the cloud, how to read and write the phone's copy, and the fields of each item. */
    private abstract inner class Coll(val name: String, val schema: String) {
        /** schema: "key:type" pairs, type S string, D decimal, L whole number, N nullable whole number, B yes/no */
        abstract suspend fun local(): Map<String, Map<String, Any?>>
        abstract suspend fun write(id: String, f: Map<String, Any?>)
        abstract suspend fun remove(id: String)
        /**
         * The first time this phone meets an item that it also has (no record of an earlier sync, as on a phone
         * joining an account or the move to a new project), which copy to keep. Most lists take the cloud's; settings
         * combine the two, so a phone that signed in first with empty settings can't wipe another phone's.
         */
        open fun firstMerge(local: Map<String, Any?>, remote: Map<String, Any?>): Map<String, Any?> = remote
        fun canon(data: Map<String, Any?>): Map<String, Any?> = schema.split(',').associate { kv ->
            val (k, t) = kv.split(':')
            val v = data[k]
            k to when (t) {
                "S" -> (v as? String) ?: ""
                "D" -> (v as? Number)?.toDouble() ?: 0.0
                "L" -> (v as? Number)?.toLong() ?: 0L
                "N" -> (v as? Number)?.toLong()
                else -> (v as? Boolean) ?: false
            }
        }
    }

    private val movies = object : Coll("alist_movies",
        "date:S,title:S,ticket:D,fee:D,format:S,language:S,theater:S,screen:N,showtime:S,alist:S,notes:S,swag:S,amc:B,threeD:B,posterPath:S,rating:L,concessions:D,concessionsPay:S,concessionItems:S") {
        override suspend fun local() = dao.allMovies().filter { it.uid.isNotBlank() }.associate { m ->
            m.uid to mapOf<String, Any?>("date" to m.date, "title" to m.title, "ticket" to m.ticket, "fee" to m.fee, "format" to m.format,
                "language" to m.language, "theater" to m.theater, "screen" to m.screen?.toLong(), "showtime" to m.showtime, "alist" to m.alist,
                "notes" to m.notes, "swag" to m.swag, "amc" to m.amc, "threeD" to m.threeD, "posterPath" to m.posterPath,
                "rating" to m.rating.toLong(), "concessions" to m.concessions, "concessionsPay" to m.concessionsPay, "concessionItems" to m.concessionItems)
        }
        override suspend fun write(id: String, f: Map<String, Any?>) {
            val old = dao.movieByUid(id)
            dao.upsert(Movie(id = old?.id ?: 0, date = f["date"] as String, title = f["title"] as String, ticket = f["ticket"] as Double,
                fee = f["fee"] as Double, format = f["format"] as String, language = f["language"] as String, theater = f["theater"] as String,
                screen = (f["screen"] as Long?)?.toInt(), showtime = f["showtime"] as String, alist = f["alist"] as String,
                notes = f["notes"] as String, swag = f["swag"] as String, amc = f["amc"] as Boolean, threeD = f["threeD"] as Boolean,
                posterPath = f["posterPath"] as String, rating = (f["rating"] as Long).toInt(), concessions = f["concessions"] as Double,
                concessionsPay = f["concessionsPay"] as String, concessionItems = f["concessionItems"] as String, uid = id))
        }
        override suspend fun remove(id: String) = dao.deleteMovieByUid(id)
    }

    private val subs = object : Coll("alist_subs", "year:L,month:L,amount:D") {
        override suspend fun local() = dao.allSubs().associate { "${it.year}-${it.month}" to mapOf<String, Any?>("year" to it.year.toLong(), "month" to it.month.toLong(), "amount" to it.amount) }
        override suspend fun write(id: String, f: Map<String, Any?>) =
            dao.upsertSub(SubPayment((f["year"] as Long).toInt(), (f["month"] as Long).toInt(), f["amount"] as Double))
        override suspend fun remove(id: String) {
            val (y, m) = id.split('-').map { it.toInt() }
            dao.deleteSubAt(y, m)
        }
    }

    private fun optionId(o: Option) = o.type + "_" + sha1(o.value.trim().lowercase()).take(12)
    private val options = object : Coll("alist_options", "type:S,value:S,sortOrder:L") {
        override suspend fun local() = dao.allOptions().associate { optionId(it) to mapOf<String, Any?>("type" to it.type, "value" to it.value, "sortOrder" to it.sortOrder.toLong()) }
        override suspend fun write(id: String, f: Map<String, Any?>) {
            dao.deleteOptionAt(f["type"] as String, f["value"] as String)
            dao.addOption(Option(f["type"] as String, f["value"] as String, (f["sortOrder"] as Long).toInt()))
        }
        override suspend fun remove(id: String) {
            dao.allOptions().firstOrNull { optionId(it) == id }?.let { dao.deleteOption(it) }
        }
    }

    private val watch = object : Coll("alist_watch", "tmdbId:L,title:S,releaseDate:S,posterPath:S,addedAt:L,saleAt:L,saleAt2:L") {
        override suspend fun local() = dao.allWatch().associate { it.tmdbId.toString() to mapOf<String, Any?>("tmdbId" to it.tmdbId.toLong(), "title" to it.title,
            "releaseDate" to it.releaseDate, "posterPath" to it.posterPath, "addedAt" to it.addedAt, "saleAt" to it.saleAt, "saleAt2" to it.saleAt2) }
        override suspend fun write(id: String, f: Map<String, Any?>) =
            dao.addWatch(WatchItem((f["tmdbId"] as Long).toInt(), f["title"] as String, f["releaseDate"] as String, f["posterPath"] as String, f["addedAt"] as Long,
                saleAt = f["saleAt"] as Long, saleAt2 = f["saleAt2"] as Long))
        override suspend fun remove(id: String) = dao.deleteWatchAt(id.toInt())
    }

    /**
     * A few settings that should follow the person: membership price and charge day, chosen posters and the
     * background gradient. A charge day of 0 means not set (an account from before 1.3.1 reads as 0).
     */
    private val prefs = object : Coll("alist_prefs", "membership_price:D,custom_posters:S,gradient:L,bill_day:L") {
        override suspend fun local(): Map<String, Map<String, Any?>> = mapOf("main" to mapOf<String, Any?>(
            "membership_price" to settings.getFloat("membership_price", 0f).toDouble(),
            "custom_posters" to (settings.getString("custom_posters", "{}") ?: "{}"),
            "gradient" to settings.getInt("gradient", 0).toLong(),
            "bill_day" to settings.getInt("bill_day", 0).toLong()))
        override suspend fun write(id: String, f: Map<String, Any?>) {
            settings.edit().putFloat("membership_price", (f["membership_price"] as Double).toFloat())
                .putString("custom_posters", f["custom_posters"] as String).putInt("gradient", (f["gradient"] as Long).toInt())
                .putInt("bill_day", (f["bill_day"] as Long).toInt()).apply()
            onPrefsApplied()
        }
        /** A setting left at its default in the cloud keeps this phone's value; chosen posters from both are kept. */
        override fun firstMerge(local: Map<String, Any?>, remote: Map<String, Any?>): Map<String, Any?> {
            fun pick(key: String, unset: Any) = if (remote[key] == unset) local[key] else remote[key]
            val posters = runCatching {
                val both = org.json.JSONObject((local["custom_posters"] as? String) ?: "{}")
                val cloud = org.json.JSONObject((remote["custom_posters"] as? String) ?: "{}")
                cloud.keys().forEach { k -> both.put(k, cloud.get(k)) }
                both.toString()
            }.getOrElse { remote["custom_posters"] }
            return mapOf("membership_price" to pick("membership_price", 0.0), "custom_posters" to posters,
                "gradient" to pick("gradient", 0L), "bill_day" to pick("bill_day", 0L))
        }
        override suspend fun remove(id: String) {}
    }

    private val colls = listOf(movies, subs, options, watch, prefs)

    // ---------------- start / stop ----------------

    /** Begin syncing for this account. Safe to call again for the same account. */
    @OptIn(FlowPreview::class)
    fun start(newUid: String) {
        if (uid == newUid) return
        stop()
        uid = newUid
        snaps = colls.associate { it.name to loadSnap(newUid, it.name) }
        status.value = "Syncing…"
        val first = colls.associateWith { CompletableDeferred<Unit>() }
        job = scope.launch {
            // ids first, so visits already on this phone match the same visits in the cloud instead of becoming copies
            mutex.withLock { runCatching { ensureUids() } }
            regs = colls.map { c ->
                root(newUid, c.name).addSnapshotListener { qs, err ->
                    if (err != null) { status.value = "Sync problem (${err.code.name.lowercase()}). Your data is safe on this phone."; return@addSnapshotListener }
                    if (qs != null) scope.launch { mutex.withLock { runCatching { applyRemote(c, qs) } }; first.getValue(c).complete(Unit) }
                }
            }
            first.values.awaitAll()
            runCatching { onFirstSync() }
            val changes = merge(dao.movies().map { }, dao.subs().map { }, dao.options().map { }, dao.watchlist().map { }, poke.receiveAsFlow())
            changes.onStart { emit(Unit) }.debounce(1500).collect {
                mutex.withLock { runCatching { pushLocal() }.onFailure { status.value = "Sync problem: ${it.message ?: "error"}" } }
            }
        }
    }

    fun stop() {
        job?.cancel(); job = null
        regs.forEach { it.remove() }; regs = emptyList()
        uid = null
        snaps = emptyMap()
    }

    /** Ask for a sync now (after a setting changed, or the person pulled to refresh). */
    fun poke() { poke.trySend(Unit) }

    // ---------------- cloud → phone ----------------

    private suspend fun applyRemote(c: Coll, qs: QuerySnapshot) {
        val snap = snaps[c.name] ?: return
        if (c === movies) ensureUids()
        val localItems = c.local()
        val local = localItems.mapValues { hash(it.value) }.toMutableMap()
        var changed = false
        for (ch in qs.documentChanges) {
            val id = ch.document.id
            if (ch.document.metadata.hasPendingWrites()) continue            // our own write, not confirmed yet
            when (ch.type) {
                DocumentChange.Type.ADDED, DocumentChange.Type.MODIFIED -> {
                    val f = c.canon(ch.document.data)
                    val rh = hash(f)
                    val lh = local[id]
                    if (lh == rh) { snap[id] = rh; continue }
                    val synced = snap[id]
                    if (lh != null && synced != null && lh != synced) continue   // changed on this phone since the last sync: it wins and goes up
                    // never synced here but on this phone too: the list decides (if the result differs from the cloud, it goes up next)
                    val keep = localItems[id]?.takeIf { synced == null }?.let { c.firstMerge(it, f) } ?: f
                    c.write(id, keep); local[id] = hash(keep); snap[id] = rh; changed = true
                }
                DocumentChange.Type.REMOVED -> {
                    val lh = local[id]
                    if (lh != null && lh == snap[id]) { c.remove(id); local.remove(id); changed = true }
                    snap.remove(id)
                }
            }
        }
        saveSnap(c.name)
        if (changed) { runCatching { MonthWidget.refresh(app) }; stamp("Synced") }
    }

    // ---------------- phone → cloud ----------------

    private suspend fun pushLocal() {
        val u = uid ?: return
        ensureUids()
        var sent = 0
        var held = 0
        for (c in colls) {
            val snap = snaps[c.name] ?: continue
            val local = c.local()
            val writes = local.filter { (id, f) -> snap[id] != hash(f) }
            var deletes = snap.keys - local.keys
            if (deletes.size > 25 && deletes.size * 2 > snap.size) { held += deletes.size; deletes = emptySet() }   // looks like a mistake; keep the cloud copy
            if (writes.isEmpty() && deletes.isEmpty()) continue
            val ops = writes.map { Triple(it.key, it.value, false) } + deletes.map { Triple(it, emptyMap<String, Any?>(), true) }
            ops.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (id, f, del) ->
                    val ref = root(u, c.name).document(id)
                    if (del) batch.delete(ref) else batch.set(ref, f + ("updatedAt" to FieldValue.serverTimestamp()))
                }
                batch.commit().addOnFailureListener { e ->
                    status.value = "Couldn’t save to your account: ${e.message?.take(80) ?: "error"}. It will retry."
                    chunk.forEach { snap.remove(it.first) }   // so the next sync sends them again
                }
            }
            writes.forEach { (id, f) -> snap[id] = hash(f) }
            deletes.forEach { snap.remove(it) }
            saveSnap(c.name)
            sent += writes.size + deletes.size
        }
        if (held > 0) status.value = "Held back deleting $held items because that looked like a mistake. Nothing was removed from your account."
        else stamp("Synced")
    }

    /** Gives every visit a stable id. The id comes from the visit itself, so two phones that already hold the same visits agree on it. */
    suspend fun ensureUids() {
        val all = dao.allMovies()
        val used = all.map { it.uid }.filter { it.isNotBlank() }.toMutableSet()
        for (m in all.filter { it.uid.isBlank() }.sortedBy { it.id }) {
            val base = sha1("${m.date}|${m.title.trim().lowercase()}|${m.showtime}|${m.theater.trim().lowercase()}|${m.amc}").take(20)
            var u = base; var n = 2
            while (!used.add(u)) { u = "$base-$n"; n++ }
            dao.setUid(m.id, u)
        }
    }

    // ---------------- sign out / delete ----------------

    /** Makes sure everything is saved to the account, then clears this phone (the data stays in the account). */
    suspend fun signOutAndClear(): Boolean {
        val saved = withTimeoutOrNull(15000) { mutex.withLock { pushLocal() }; db.waitForPendingWrites().await(); true }
        if (saved != true) return false
        stop()
        wipeLocal()
        return true
    }

    /** Deletes this account's A-List data from the cloud and clears this phone. */
    suspend fun deleteCloudData(): Result<Unit> = runCatching {
        val u = uid ?: Firebase.auth.currentUser?.uid ?: error("Not signed in")
        stop()
        for (c in colls) {
            val docs = root(u, c.name).get().await().documents
            docs.chunked(400).forEach { chunk -> db.batch().also { b -> chunk.forEach { b.delete(it.reference) } }.commit().await() }
        }
        store.edit().clear().apply()
        wipeLocal()
    }

    private suspend fun wipeLocal() {
        dao.deleteAllMovies(); dao.deleteAllSubs(); dao.deleteAllOptions(); dao.deleteAllWatch()
        store.edit().clear().apply()
        // The account's own settings go too, so the next account on this phone starts clean (and never uploads them
        // as its own); they come back from the cloud at the next sign-in. The phone's look (theme, sky) stays.
        settings.edit().remove("membership_price").remove("bill_day").remove("custom_posters").remove("gradient")
            .remove("welcome_done").apply()
        runCatching { MonthWidget.refresh(app) }
    }

    // ---------------- helpers ----------------

    private fun root(u: String, name: String) = db.collection("users").document(u).collection(name)

    private fun stamp(word: String) {
        status.value = word + " · " + java.text.SimpleDateFormat("MMM d, h:mm a", java.util.Locale.US).format(java.util.Date())
    }

    private fun loadSnap(u: String, name: String): MutableMap<String, String> {
        val j = runCatching { JSONObject(store.getString("snap_${u}_$name", "{}") ?: "{}") }.getOrNull() ?: return mutableMapOf()
        return j.keys().asSequence().associateWith { j.getString(it) }.toMutableMap()
    }

    private fun saveSnap(name: String) {
        val u = uid ?: return
        val j = JSONObject(); snaps[name]?.forEach { (k, v) -> j.put(k, v) }
        store.edit().putString("snap_${u}_$name", j.toString()).apply()
    }

    private fun norm(v: Any?): String = when (v) {
        null -> ""
        is Number -> BigDecimal(v.toString()).stripTrailingZeros().toPlainString()
        else -> v.toString()
    }

    private fun hash(f: Map<String, Any?>): String = sha1(f.toSortedMap().entries.joinToString("\u0001") { it.key + "=" + norm(it.value) })

    companion object {
        fun sha1(s: String): String = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
