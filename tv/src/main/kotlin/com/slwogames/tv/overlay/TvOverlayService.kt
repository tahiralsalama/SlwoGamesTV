package com.slwogames.tv.overlay

import android.app.*
import android.content.Context
import android.content.Intent
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.slwogames.tv.MainActivity
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.ApplicationEngine
import io.ktor.server.engine.embeddedServer
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.flow.*
import org.json.JSONObject
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.SecureRandom

data class TvStatusState(
    val ip: String = "0.0.0.0",
    val port: Int = 8765,
    val token: String = "",
    val connectedPhone: String? = null,
    val overlayGranted: Boolean = false,
    val visible: Boolean = true,
    val fontScale: Float = 1.0f,
    val lastText: String = "",
    val selectedGame: String = "لعبة غير محددة"
)

class TvOverlayService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var overlay: AdaptiveOverlayController
    private var server: ApplicationEngine? = null
    private var nsdManager: NsdManager? = null
    private var nsdListener: NsdManager.RegistrationListener? = null

    override fun onCreate() {
        super.onCreate()
        active = this
        overlay = AdaptiveOverlayController(this)
        startForeground(4041, buildNotification())
        boot()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TEST -> overlay.renderBlocks(
                listOf(
                    AdaptiveBlockUi(1, "رسالة واردة من ليستر: تفقّد الهاتف!", 0.72f, 0.56f, 0.24f, 0.14f, "#1E3A8A", "#FFFFFF", 242, false),
                    AdaptiveBlockUi(2, "قائمة المهمات — العثور على المركبة", 0.05f, 0.06f, 0.30f, 0.08f, "#18181B", "#FACC15", 240, false),
                    AdaptiveBlockUi(3, "تمسّك بموقعك! البوابة القديمة تُفتح الآن.", 0.20f, 0.84f, 0.60f, 0.09f, "#0A0E17", "#FFFFFF", 230, true)
                )
            )
            ACTION_REFRESH -> refreshMode()
            ACTION_TOGGLE_VIS -> {
                val v = !_state.value.visible
                overlay.visible = v
                _state.update { it.copy(visible = v) }
            }
            ACTION_FONT_UP -> {
                val f = (_state.value.fontScale + 0.1f).coerceAtMost(1.6f)
                overlay.fontScale = f
                _state.update { it.copy(fontScale = f) }
            }
            ACTION_FONT_DOWN -> {
                val f = (_state.value.fontScale - 0.1f).coerceAtLeast(0.7f)
                overlay.fontScale = f
                _state.update { it.copy(fontScale = f) }
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onDestroy() {
        active = null
        runCatching { server?.stop(300, 700) }
        nsdListener?.let { runCatching { nsdManager?.unregisterService(it) } }
        overlay.detach()
        scope.cancel()
        super.onDestroy()
    }

    private fun boot() {
        val prefs = getSharedPreferences("slwo_tv_prefs", Context.MODE_PRIVATE)
        val tok = prefs.getString("token", null) ?: (100000 + SecureRandom().nextInt(900000)).toString().also {
            prefs.edit().putString("token", it).apply()
        }
        val ip = getLocalIp()
        val tvName = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "TCL Google TV" }
        _state.update { it.copy(ip = ip, token = tok) }
        refreshMode()
        startWsServer(tvName)
        registerNsd(tvName, tok)
    }

    private fun startWsServer(tvName: String) {
        server = embeddedServer(CIO, port = 8765, host = "0.0.0.0") {
            install(WebSockets)
            routing {
                webSocket("/slwogames") {
                    var authed = false
                    try {
                        incoming.consumeEach { frame ->
                            if (frame !is Frame.Text) return@consumeEach
                            val obj = runCatching { JSONObject(frame.readText()) }.getOrNull() ?: return@consumeEach
                            when (obj.optString("type")) {
                                "auth" -> {
                                    authed = obj.optString("token") == _state.value.token
                                    val dev = obj.optString("deviceName", "Phone")
                                    val game = obj.optString("gameName", "لعبة غير محددة")
                                    send(Frame.Text(JSONObject().put("type", "auth_result").put("accepted", authed).put("tvName", tvName).toString()))
                                    if (authed) {
                                        _state.update { it.copy(connectedPhone = dev, selectedGame = game) }
                                        overlay.renderBlocks(listOf(AdaptiveBlockUi(9999, "تم الاتصال بـ $dev بنجاح", 0.25f, 0.84f, 0.50f, 0.08f, "#0A0E17", "#4ADE80", 238, true)), 3000L)
                                    }
                                }
                                "adaptive_frame" -> if (authed) {
                                    val arr = obj.optJSONArray("blocks") ?: return@consumeEach
                                    val list = mutableListOf<AdaptiveBlockUi>()
                                    for (i in 0 until arr.length()) {
                                        val b = arr.getJSONObject(i)
                                        list.add(
                                            AdaptiveBlockUi(
                                                id = b.optInt("id", 0),
                                                arabicText = b.optString("ar"),
                                                normX = b.optDouble("x", 0.2).toFloat(),
                                                normY = b.optDouble("y", 0.82).toFloat(),
                                                normW = b.optDouble("w", 0.5).toFloat(),
                                                normH = b.optDouble("h", 0.08).toFloat(),
                                                bgHex = b.optString("bg", "#0A0E17"),
                                                fgHex = b.optString("fg", "#FFFFFF"),
                                                bgAlpha = b.optInt("alpha", 238),
                                                isBottom = b.optBoolean("bottom", true),
                                                state = b.optString("state", "LOCKED"),
                                                remoteFontScale = b.optDouble("fontScale", 1.0).toFloat(),
                                                replaceBg = b.optBoolean("replaceBg", true)
                                            )
                                        )
                                    }
                                    list.lastOrNull()?.let { last -> _state.update { it.copy(lastText = last.arabicText) } }
                                    overlay.renderBlocks(list)
                                }
                                "clear_overlay" -> if (authed) {
                                    overlay.clearAll()
                                }
                            }
                        }
                    } finally {
                        if (authed) _state.update { it.copy(connectedPhone = null) }
                    }
                }
            }
        }.start(wait = false)
    }

    private fun registerNsd(tvName: String, token: String) {
        nsdManager = getSystemService(Context.NSD_SERVICE) as? NsdManager
        val info = NsdServiceInfo().apply {
            serviceName = "SlwoGamesTV-${tvName.take(15)}"
            serviceType = "_slwogames._tcp."
            port = 8765
            setAttribute("tvName", tvName)
            setAttribute("token", token)
        }
        val l = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(p0: NsdServiceInfo) = Unit
            override fun onRegistrationFailed(p0: NsdServiceInfo, p1: Int) = Unit
            override fun onServiceUnregistered(p0: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(p0: NsdServiceInfo, p1: Int) = Unit
        }
        nsdListener = l
        runCatching { nsdManager?.registerService(info, NsdManager.PROTOCOL_DNS_SD, l) }
    }

    fun refreshMode() {
        val canDraw = Settings.canDrawOverlays(this)
        val acc = SlwoAccessibilityService.isRunning
        _state.update { it.copy(overlayGranted = canDraw || acc) }
        if (canDraw) overlay.attach(false) else if (acc) overlay.attach(true)
    }

    private fun getLocalIp(): String = runCatching {
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
            ?.hostAddress ?: "127.0.0.1"
    }.getOrDefault("127.0.0.1")

    private fun buildNotification() = run {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) nm.createNotificationChannel(NotificationChannel("slwo_tv", "Slwo games TV", NotificationManager.IMPORTANCE_LOW))
        val pi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        NotificationCompat.Builder(this, "slwo_tv")
            .setContentTitle("Slwo games TV").setContentText("الترجمة التكيفية جاهزة فوق HDMI")
            .setSmallIcon(android.R.drawable.ic_dialog_info).setContentIntent(pi).setOngoing(true).build()
    }

    companion object {
        const val ACTION_TEST = "com.slwogames.tv.TEST"
        const val ACTION_REFRESH = "com.slwogames.tv.REFRESH"
        const val ACTION_TOGGLE_VIS = "com.slwogames.tv.TOGGLE"
        const val ACTION_FONT_UP = "com.slwogames.tv.FONT_UP"
        const val ACTION_FONT_DOWN = "com.slwogames.tv.FONT_DOWN"
        private val _state = MutableStateFlow(TvStatusState())
        val state: StateFlow<TvStatusState> = _state.asStateFlow()
        @Volatile private var active: TvOverlayService? = null

        fun start(ctx: Context) {
            val i = Intent(ctx, TvOverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(i) else ctx.startService(i)
        }
        fun send(ctx: Context, action: String) {
            val i = Intent(ctx, TvOverlayService::class.java).setAction(action)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(i) else ctx.startService(i)
        }
        fun notifyAccessibilityChanged() { active?.refreshMode() }
    }
}
