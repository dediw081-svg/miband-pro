package com.bangunweb.mibandpro

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import com.xiaomi.xms.wearable.Wearable
import com.xiaomi.xms.wearable.auth.AuthApi
import com.xiaomi.xms.wearable.auth.Permission
import com.xiaomi.xms.wearable.exception.AppNotInstalledException
import com.xiaomi.xms.wearable.exception.DeviceDisconnectedException
import com.xiaomi.xms.wearable.exception.PermissionDeniedException
import com.xiaomi.xms.wearable.exception.SignatureVerifyFailedException
import com.xiaomi.xms.wearable.message.MessageApi
import com.xiaomi.xms.wearable.message.OnMessageReceivedListener
import com.xiaomi.xms.wearable.node.NodeApi
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class WatchLinkStatus(
    val connected: Boolean,
    val ready: Boolean,
    val needPermission: Boolean,
    val message: String
)

object VelaInterconnect {
    private const val CHUNK_CHARS = 2000
    private const val CHUNK_TIMEOUT_MS = 2500L
    private const val FOK_TIMEOUT_MS = 3500L

    private val main = Handler(Looper.getMainLooper())
    private val listeners = mutableSetOf<(WatchLinkStatus) -> Unit>()

    private var initialized = false
    private var nodeApi: NodeApi? = null
    private var messageApi: MessageApi? = null
    private var authApi: AuthApi? = null
    private var nodeId: String? = null
    private var listenerNodeId: String? = null
    private var watchReady = false
    private var needPermission = false
    private var statusMessage = "Belum terhubung ke Mi Band."

    var onWatchReady: (() -> Unit)? = null
    var onFrameDone: ((Boolean) -> Unit)? = null

    private var frameId = 0
    private var frameChunks: List<String> = emptyList()
    private var frameNext = 0
    private var frameRetries = 0
    private var frameBusy = false
    private var awaitingFok = false
    private var pendingFrame: ByteArray? = null
    private var frameTimeout: Runnable? = null
    private var lastStateJson = ""

    private val messageListener = OnMessageReceivedListener { _, message ->
        if (message == null) return@OnMessageReceivedListener
        main.post { handleIncoming(message) }
    }

    private fun handleIncoming(message: ByteArray) {
        try {
            val text = String(message, Charsets.UTF_8)
            val obj = JSONObject(text)
            when (obj.optString("t")) {
                "hi" -> {
                    cancelFrame()
                    watchReady = true
                    needPermission = false
                    statusMessage = "Aplikasi peta di jam siap."
                    emit()
                    onWatchReady?.invoke()
                }
                "bye" -> {
                    watchReady = false
                    cancelFrame()
                    statusMessage = "Aplikasi peta di jam ditutup."
                    emit()
                }
                "fa" -> onAck(obj.optInt("id", -1), obj.optInt("i", -1))
                "fok" -> {
                    if (frameBusy && obj.optInt("id", -1) == frameId) finishFrame(true)
                }
                "ferr" -> {
                    if (frameBusy && obj.optInt("id", -1) == frameId) {
                        val err = obj.optString("err", "?")
                        val info = when (err) {
                            "decode" -> "gambar peta rusak"
                            "empty" -> "gambar peta kosong"
                            "busy" -> "jam masih menulis gambar"
                            "write" -> "jam gagal menyimpan gambar"
                            "cachewrite" -> "jam gagal menyimpan gambar"
                            "show" -> "jam gagal menampilkan gambar"
                            else -> err
                        }
                        statusMessage = "Peta belum tampil di jam ($info). Pastikan aplikasi jam versi terbaru."
                        emit()
                        finishFrame(false)
                    }
                }
            }
        } catch (e: Exception) {
            // pesan rusak diabaikan
        }
    }

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val app = context.applicationContext
        try {
            nodeApi = Wearable.getNodeApi(app)
            messageApi = Wearable.getMessageApi(app)
            authApi = Wearable.getAuthApi(app)
        } catch (e: Throwable) {
            statusMessage = "Gagal memuat koneksi Mi Band: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    fun addListener(l: (WatchLinkStatus) -> Unit) {
        listeners.add(l)
        l(status())
    }

    fun removeListener(l: (WatchLinkStatus) -> Unit) {
        listeners.remove(l)
    }

    fun status(): WatchLinkStatus =
        WatchLinkStatus(nodeId != null, watchReady, needPermission, statusMessage)

    fun isReady(): Boolean = watchReady

    fun isFrameBusy(): Boolean = frameBusy

    private fun emit() {
        val st = status()
        main.post {
            listeners.toList().forEach {
                try {
                    it(st)
                } catch (e: Exception) {
                    // abaikan
                }
            }
        }
    }

    private fun setStatus(msg: String) {
        statusMessage = msg
        emit()
    }

    private fun humanError(e: Throwable?): String {
        val ex = e ?: return "Gagal menghubungi Mi Band."
        return when (ex) {
            is AppNotInstalledException ->
                "Aplikasi peta MiBand Pro belum terpasang di jam. Salin RPK lalu pasang lewat Mi Fitness."
            is SignatureVerifyFailedException ->
                "Aplikasi peta di jam tidak cocok dengan APK ini. Hapus aplikasi jam lama, lalu pasang ulang MiBandPro-watch.rpk dari MiBand Pro."
            is PermissionDeniedException ->
                "Izin koneksi jam belum diberikan. Tekan Izinkan akses."
            is DeviceDisconnectedException ->
                "Mi Band terputus. Sambungkan lagi lewat Mi Fitness."
            else -> {
                val m = ex.message
                if (!m.isNullOrBlank()) "Gagal menghubungi jam: $m" else "Gagal menghubungi jam. Coba lagi."
            }
        }
    }

    fun refresh() {
        initAppIfNeeded()
        val api = nodeApi
        if (api == null) {
            setStatus(statusMessage)
            return
        }
        try {
            api.connectedNodes
                .addOnSuccessListener { nodes ->
                    val node = nodes?.firstOrNull()
                    if (node == null) {
                        nodeId = null
                        watchReady = false
                        cancelFrame()
                        setStatus("Mi Band belum terhubung. Buka Mi Fitness lalu sambungkan Mi Band 9.")
                        return@addOnSuccessListener
                    }
                    val id = node.id
                    nodeId = id
                    attachListener(id)
                    checkPermission(id)
                }
                .addOnFailureListener { e ->
                    nodeId = null
                    watchReady = false
                    cancelFrame()
                    setStatus(humanError(e))
                }
        } catch (e: Throwable) {
            setStatus(humanError(e))
        }
    }

    private fun initAppIfNeeded() {
        if (!initialized) {
            statusMessage = "Koneksi jam belum siap."
        }
    }

    private fun attachListener(id: String) {
        val api = messageApi ?: return
        if (listenerNodeId == id) return
        val old = listenerNodeId
        listenerNodeId = id
        try {
            if (old != null) {
                try {
                    api.removeListener(old)
                } catch (e: Exception) {
                    // abaikan
                }
            }
            api.addListener(id, messageListener)
                .addOnSuccessListener { _ -> }
                .addOnFailureListener { e -> setStatus(humanError(e)) }
        } catch (e: Throwable) {
            setStatus(humanError(e))
        }
    }

    private fun checkPermission(id: String) {
        val api = authApi ?: return
        try {
            api.checkPermission(id, Permission.DEVICE_MANAGER)
                .addOnSuccessListener { granted ->
                    if (granted == true) {
                        needPermission = false
                        if (watchReady) {
                            setStatus("Aplikasi peta di jam siap.")
                        } else {
                            setStatus("Mi Band 9 terhubung. Tekan Buka peta di jam.")
                        }
                    } else {
                        needPermission = true
                        watchReady = false
                        setStatus("Tekan Izinkan akses agar MiBand Pro bisa mengirim peta ke jam.")
                    }
                }
                .addOnFailureListener { e ->
                    if (e is PermissionDeniedException) {
                        needPermission = true
                        setStatus(humanError(e))
                    } else {
                        setStatus(humanError(e))
                    }
                }
        } catch (e: Throwable) {
            setStatus(humanError(e))
        }
    }

    fun requestPermission() {
        val id = nodeId
        val api = authApi
        if (id == null || api == null) {
            refresh()
            setStatus("Sambungkan Mi Band 9 lewat Mi Fitness terlebih dahulu.")
            return
        }
        try {
            api.requestPermission(id, Permission.DEVICE_MANAGER)
                .addOnSuccessListener { _ ->
                    needPermission = false
                    statusMessage = "Izin jam diberikan."
                    emit()
                    refresh()
                }
                .addOnFailureListener { e -> setStatus(humanError(e)) }
        } catch (e: Throwable) {
            setStatus(humanError(e))
        }
    }

    fun openWatchApp() {
        val id = nodeId
        val api = nodeApi
        if (id == null || api == null) {
            refresh()
            setStatus("Sambungkan Mi Band 9 lewat Mi Fitness terlebih dahulu.")
            return
        }
        if (needPermission) {
            val auth = authApi
            if (auth != null) {
                try {
                    auth.requestPermission(id, Permission.DEVICE_MANAGER)
                        .addOnSuccessListener { _ ->
                            needPermission = false
                            emit()
                            launchWatch(id)
                        }
                        .addOnFailureListener { e -> setStatus(humanError(e)) }
                } catch (e: Throwable) {
                    setStatus(humanError(e))
                }
                return
            }
        }
        launchWatch(id)
    }

    private fun launchWatch(id: String) {
        val api = nodeApi ?: return
        try {
            api.launchWearApp(id, "/pages/index")
                .addOnSuccessListener { _ -> setStatus("Sedang membuka aplikasi peta di jam...") }
                .addOnFailureListener { e ->
                    if (e is AppNotInstalledException || e is SignatureVerifyFailedException ||
                        e is DeviceDisconnectedException || e is PermissionDeniedException
                    ) {
                        setStatus(humanError(e))
                    } else {
                        try {
                            api.launchWearApp(id, "/home")
                                .addOnSuccessListener { _ -> setStatus("Sedang membuka aplikasi peta di jam...") }
                                .addOnFailureListener { e2 -> setStatus(humanError(e2)) }
                        } catch (t: Throwable) {
                            setStatus(humanError(t))
                        }
                    }
                }
        } catch (e: Throwable) {
            setStatus(humanError(e))
        }
    }

    fun clearPendingFrames() {
        pendingFrame = null
    }

    private fun cancelFrame() {
        cancelTimeout()
        frameBusy = false
        awaitingFok = false
        pendingFrame = null
        frameChunks = emptyList()
        frameNext = 0
    }

    private fun fmtDist(m: Double): String =
        if (m >= 1000.0) String.format(Locale.US, "%.1f km", m / 1000.0) else "${m.toInt()} m"

    fun sendState(s: NavUiState, seq: Int) {
        try {
            val eta = SimpleDateFormat("HH:mm", Locale.US)
                .format(Date(System.currentTimeMillis() + (s.remainingSec * 1000).toLong()))
            val o = JSONObject()
            o.put("t", "s")
            o.put("seq", seq)
            o.put("act", if (s.active) 1 else 0)
            o.put("arr", if (s.arrived) 1 else 0)
            o.put("dist", fmtDist(s.distToTurnM.toDouble()))
            o.put("ins", s.instruction.ifBlank { "Lanjut lurus" })
            o.put("dir", Routes.dirFor(s.instruction))
            o.put("next", s.nextInstruction)
            o.put("rem", fmtDist(s.remainingM))
            o.put("eta", eta)
            o.put("off", if (s.offRoute) 1 else 0)
            lastStateJson = o.toString()
            if (watchReady) sendRaw(lastStateJson)
        } catch (e: Exception) {
            // abaikan
        }
    }

    fun sendFrame(jpeg: ByteArray) {
        if (!watchReady) return
        if (frameBusy) {
            pendingFrame = jpeg
            return
        }
        startFrame(jpeg)
    }

    private fun startFrame(jpeg: ByteArray) {
        val b64 = try {
            Base64.encodeToString(jpeg, Base64.NO_WRAP)
        } catch (e: Exception) {
            return
        }
        if (b64.isEmpty()) return
        val n = (b64.length + CHUNK_CHARS - 1) / CHUNK_CHARS
        if (n < 1 || n > 80) return
        val chunks = ArrayList<String>(n)
        var off = 0
        while (off < b64.length) {
            val end = minOf(off + CHUNK_CHARS, b64.length)
            chunks.add(b64.substring(off, end))
            off = end
        }
        cancelTimeout()
        frameId += 1
        frameChunks = chunks
        frameNext = 0
        frameRetries = 0
        frameBusy = true
        awaitingFok = false
        sendChunk(0)
    }

    private fun sendChunk(i: Int) {
        if (!frameBusy || i !in frameChunks.indices) {
            finishFrame(false)
            return
        }
        try {
            val o = JSONObject()
            o.put("t", "f")
            o.put("id", frameId)
            o.put("n", frameChunks.size)
            o.put("i", i)
            o.put("d", frameChunks[i])
            if (!sendRaw(o.toString())) {
                finishFrame(false)
                return
            }
        } catch (e: Exception) {
            finishFrame(false)
            return
        }
        scheduleTimeout(CHUNK_TIMEOUT_MS) {
            if (!frameBusy || awaitingFok || frameNext != i) return@scheduleTimeout
            frameRetries += 1
            if (frameRetries <= 2) {
                sendChunk(i)
            } else {
                finishFrame(false)
            }
        }
    }

    private fun onAck(id: Int, i: Int) {
        if (!frameBusy || id != frameId || awaitingFok) return
        if (i != frameNext) return
        cancelTimeout()
        frameNext += 1
        frameRetries = 0
        if (frameNext < frameChunks.size) {
            sendChunk(frameNext)
        } else {
            awaitingFok = true
            scheduleTimeout(FOK_TIMEOUT_MS) {
                if (frameBusy && awaitingFok) finishFrame(false)
            }
        }
    }

    private fun finishFrame(ok: Boolean) {
        cancelTimeout()
        val complete = ok
        frameBusy = false
        awaitingFok = false
        frameChunks = emptyList()
        frameNext = 0
        frameRetries = 0
        try {
            onFrameDone?.invoke(complete)
        } catch (e: Exception) {
            // abaikan
        }
        val next = pendingFrame
        pendingFrame = null
        if (next != null && watchReady) startFrame(next)
    }

    private fun scheduleTimeout(ms: Long, action: () -> Unit) {
        cancelTimeout()
        val r = Runnable {
            frameTimeout = null
            action()
        }
        frameTimeout = r
        main.postDelayed(r, ms)
    }

    private fun cancelTimeout() {
        val r = frameTimeout
        if (r != null) {
            main.removeCallbacks(r)
            frameTimeout = null
        }
    }

    private fun sendRaw(json: String): Boolean {
        val id = nodeId ?: return false
        val api = messageApi ?: return false
        if (!watchReady) return false
        return try {
            val data = json.toByteArray(Charsets.UTF_8)
            api.sendMessage(id, data)
                .addOnSuccessListener { _ -> }
                .addOnFailureListener { e ->
                    if (e is DeviceDisconnectedException || e is PermissionDeniedException) {
                        watchReady = false
                        cancelFrame()
                    }
                    statusMessage = humanError(e)
                    emit()
                }
            true
        } catch (e: Throwable) {
            statusMessage = humanError(e)
            emit()
            false
        }
    }
}
