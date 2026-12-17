package com.oursecretnotes.app.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.oursecretnotes.app.data.AuthRepository
import com.oursecretnotes.app.data.Backup
import com.oursecretnotes.app.data.countByType
import com.oursecretnotes.app.data.fetchAll
import com.oursecretnotes.app.data.FriendlyException
import com.oursecretnotes.app.data.ImageUtils
import com.oursecretnotes.app.data.Item
import com.oursecretnotes.app.data.ItemsRepository
import com.oursecretnotes.app.data.PairInfo
import com.oursecretnotes.app.data.PairingRepository
import com.oursecretnotes.app.data.Prefs
import com.oursecretnotes.app.data.PushTokens
import com.oursecretnotes.app.data.observeMemories
import com.oursecretnotes.app.sync.Jobs
import com.oursecretnotes.app.widget.WidgetCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class, kotlinx.coroutines.FlowPreview::class)
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = Prefs(app)
    private val ctx get() = getApplication<Application>()

    val uid = MutableStateFlow<String?>(null)
    val startError = MutableStateFlow<String?>(null)
    val nickname = MutableStateFlow(prefs.nickname)
    val pairId = MutableStateFlow(prefs.pairId)
    val myCode = MutableStateFlow(prefs.myCode)
    val busy = MutableStateFlow(false)
    /** Short message shown at the bottom of the screen. */
    val toast = MutableStateFlow<String?>(null)

    val myPairs: StateFlow<List<PairInfo>> = uid.flatMapLatest { u ->
        if (u == null) flowOf(emptyList()) else PairingRepository.observeMyPairs(u)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val feed: StateFlow<List<Item>> = combine(uid, pairId) { u, p -> if (u != null) p else null }
        .flatMapLatest { p -> if (p == null) flowOf(emptyList()) else ItemsRepository.observeFeed(p) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Photos of the day still inside their 24 hours (the screen shows the newest from each of you). */
    val todayPhotos: StateFlow<List<Item>> = combine(uid, pairId) { u, p -> if (u != null) p else null }
        .flatMapLatest { p -> if (p == null) flowOf(emptyList()) else ItemsRepository.observeTodayPhotos(p) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** How many notes/photos/doodles/voice notes are stored, for the storage meter in Settings. */
    val storageCounts = MutableStateFlow<Map<String, Long>?>(null)

    /** How many memories to load; grows by 30 as you scroll down. */
    val memoriesLimit = MutableStateFlow(30L)

    val memories: StateFlow<List<Item>> = combine(uid, pairId, memoriesLimit) { u, p, n -> if (u != null && p != null) p to n else null }
        .flatMapLatest { pn -> if (pn == null) flowOf(emptyList()) else ItemsRepository.observeMemories(pn.first, pn.second) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun loadMoreMemories() {
        if (memories.value.size >= memoriesLimit.value) memoriesLimit.value += 30
    }

    init {
        start()
        // While the app is open (even in the background), refresh the widget as soon as anything new arrives.
        viewModelScope.launch {
            combine(feed, todayPhotos) { f, p -> f.map { it.id } + p.map { it.id } }
                .distinctUntilChanged()
                .drop(1)
                .debounce(1_500)
                .collect { Jobs.refreshWidgetNow(ctx) }
        }
        // React to pairing changes coming from the server.
        viewModelScope.launch {
            combine(uid, myPairs, pairId) { u, pairs, p -> Triple(u, pairs, p) }.collect { (u, pairs, p) ->
                if (u == null) return@collect
                val active = pairs.firstOrNull { it.status == "active" }
                if (p == null && active != null) {
                    PairingRepository.onPaired(prefs, u, active)
                    myCode.value = null
                    pairId.value = active.id
                    Jobs.refreshWidgetNow(ctx)
                } else if (p != null && pairs.any { it.id == p && it.status == "unlinked" }) {
                    // The other person unlinked.
                    leavePair()
                    toast.value = "You've been unlinked. Pair again with a new code."
                }
            }
        }
        // Make sure we have a code to show whenever we're not paired.
        viewModelScope.launch {
            combine(uid, pairId) { u, p -> u to p }.collect { (u, p) ->
                if (u != null && p == null && nickname.value != null) ensureCode(u)
            }
        }
    }

    fun start() = viewModelScope.launch {
        try {
            startError.value = null
            uid.value = AuthRepository.ensureSignedIn()
            launch { runCatching { PushTokens.register() }.onFailure { Log.w(TAG, "FCM token", it) } }
        } catch (e: Exception) {
            startError.value = "Couldn't connect. Check your internet and try again.\n(${e.message})"
        }
    }

    private suspend fun ensureCode(u: String) {
        try {
            myCode.value = PairingRepository.ensureMyCode(prefs, u)
        } catch (e: Exception) {
            toast.value = e.friendly()
        }
    }

    fun setNickname(name: String) {
        val n = name.trim().take(12)
        if (n.isEmpty()) return
        prefs.nickname = n
        nickname.value = n
        val u = uid.value ?: return
        val p = pairId.value
        viewModelScope.launch {
            if (p != null) runCatching { PairingRepository.rename(p, u, n) }
            else ensureCode(u)
        }
    }

    fun submitPartnerCode(code: String) {
        val u = uid.value ?: return
        viewModelScope.launch {
            busy.value = true
            try {
                val status = PairingRepository.enterPartnerCode(prefs, u, code)
                toast.value = if (status == "active") "Linked! 💞" else "Almost! Now enter your code on their phone."
            } catch (e: Exception) {
                toast.value = e.friendly()
            } finally {
                busy.value = false
            }
        }
    }

    fun unlink() {
        val p = pairId.value ?: return
        viewModelScope.launch {
            busy.value = true
            try {
                PairingRepository.unlink(p)
                Jobs.notifyPartner(ctx, p)
                leavePair()
                toast.value = "Unlinked. Here's your new code."
            } catch (e: Exception) {
                toast.value = e.friendly()
            } finally {
                busy.value = false
            }
        }
    }

    private fun leavePair() {
        prefs.clearPair()
        pairId.value = null
        WidgetCache.clear(ctx)
        Jobs.refreshWidgetNow(ctx)
    }

    // ---- Posting ----

    private inline fun posting(block: (pairId: String, uid: String, name: String) -> Unit) {
        val p = pairId.value ?: return
        val u = uid.value ?: return
        block(p, u, nickname.value ?: "?")
        Jobs.afterLocalChange(ctx, p)
    }

    fun postNote(text: String) {
        if (text.isBlank()) return
        posting { p, u, n -> ItemsRepository.addNote(p, u, n, text.take(500)) }
        toast.value = "Note posted 💌"
    }

    fun postDoodle(png: ByteArray) {
        posting { p, u, n -> ItemsRepository.addDoodle(p, u, n, png) }
        toast.value = "Doodle posted 🎨"
    }

    fun postPhoto(uri: Uri) = viewModelScope.launch {
        busy.value = true
        try {
            val bytes = withContext(Dispatchers.Default) { ImageUtils.compressPhoto(ctx, uri) }
            posting { p, u, n -> ItemsRepository.addPhoto(p, u, n, bytes) }
            toast.value = "Photo posted 📷 On both widgets for 24 hours, then it's saved in Memories."
        } catch (e: Exception) {
            toast.value = e.friendly()
        } finally {
            busy.value = false
        }
    }

    fun postVoice(audio: ByteArray, durationMs: Long, wave: List<Int>) {
        posting { p, u, n -> ItemsRepository.addVoice(p, u, n, audio, durationMs, wave) }
        toast.value = "Voice note posted 🎤"
    }

    fun loadStorage() {
        val p = pairId.value ?: return
        viewModelScope.launch {
            storageCounts.value = runCatching { ItemsRepository.countByType(p) }
                .onFailure { Log.w(TAG, "Count failed", it) }.getOrNull()
        }
    }

    /** 💾 Writes everything into the .zip file the person picked. */
    fun backup(uri: Uri) {
        val p = pairId.value ?: return
        viewModelScope.launch {
            busy.value = true
            toast.value = "Saving your backup… 💾"
            try {
                val all = ItemsRepository.fetchAll(p)
                val r = withContext(Dispatchers.IO) { Backup.write(ctx, uri, all) }
                toast.value = "Backup saved 💾 ${r.items} memories, ${Backup.formatBytes(r.bytes)}"
            } catch (e: Exception) {
                toast.value = "Backup didn't work: ${e.message ?: e}"
            } finally {
                busy.value = false
            }
        }
    }

    fun delete(item: Item) {
        val p = pairId.value ?: return
        ItemsRepository.delete(p, item.id)
        Jobs.afterLocalChange(ctx, p)
    }

    private fun Exception.friendly() =
        if (this is FriendlyException) message ?: "Something went wrong" else "Something went wrong: ${message ?: this}"

    companion object { private const val TAG = "AppViewModel" }
}
