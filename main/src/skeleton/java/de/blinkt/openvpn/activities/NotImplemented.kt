/*
 * VPN MUSE — main screen of the skeleton build.
 *
 * Written from scratch on top of the ics-openvpn core (GPLv2, same
 * license as the core). The visual style follows the reference
 * screenshots supplied by the user; no third-party UI code is copied.
 *
 * The class keeps the name/package of the skeleton stub it replaces
 * (de.blinkt.openvpn.activities.NotImplemented) because the skeleton
 * AndroidManifest and the LogWindow alias reference it.
 */

package de.blinkt.openvpn.activities

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.blinkt.openvpn.R
import de.blinkt.openvpn.VpnProfile
import de.blinkt.openvpn.core.ConfigParser
import de.blinkt.openvpn.core.ConnectionStatus
import de.blinkt.openvpn.core.IOpenVPNServiceInternal
import de.blinkt.openvpn.core.OpenVPNService
import de.blinkt.openvpn.core.ProfileManager
import de.blinkt.openvpn.core.VPNLaunchHelper
import de.blinkt.openvpn.core.VpnStatus
import java.io.InputStreamReader
import java.util.Locale
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class MuseServer(val asset: String, val displayName: String, val flag: String)

private val MUSE_SERVERS: List<MuseServer> = listOf(
    MuseServer("albania.ovpn", "آلبانی", "🇦🇱"),
    MuseServer("iran.ovpn", "ایران", "🇮🇷"),
    MuseServer("peru.ovpn", "پرو", "🇵🇪"),
    MuseServer("denmark.ovpn", "دانمارک", "🇩🇰"),
    MuseServer("india.ovpn", "هند", "🇮🇳"),
    MuseServer("italy.ovpn", "ایتالیا", "🇮🇹"),
    MuseServer("morocco.ovpn", "مراکش", "🇲🇦"),
    MuseServer("ukraine.ovpn", "اوکراین", "🇺🇦"),
    MuseServer("cloudaxis.ovpn", "سرور شخصی", "🖥️"),
)

private enum class UiPhase { Idle, Connecting, Connected, Stopping }

private val BgTop = Color(0xFF07111F)
private val BgBottom = Color(0xFF020711)
private val Panel = Color(0xFF0A1728)
private val PanelSoft = Color(0xFF0D1D33)
private val LineBlue = Color(0xFF1D4E7A)
private val GlowBlue = Color(0xFF1E9BFF)
private val BrightBlue = Color(0xFF55C7FF)
private val TextMain = Color(0xFFF2F7FF)
private val TextSoft = Color(0xFF9FB6CC)
private val Green = Color(0xFF35E0A1)
private val Red = Color(0xFFFF6B6B)
private val Gold = Color(0xFFF4B942)

open class NotImplemented : ComponentActivity() {

    private val mainHandler = Handler(Looper.getMainLooper())

    private val phaseState = mutableStateOf(UiPhase.Idle)
    private val coreLevelState = mutableStateOf(ConnectionStatus.LEVEL_NOTCONNECTED)
    private val connectedUuidState = mutableStateOf<String?>(null)
    private val bytesInState = mutableLongStateOf(0L)
    private val bytesOutState = mutableLongStateOf(0L)
    private val rateInState = mutableLongStateOf(0L)
    private val rateOutState = mutableLongStateOf(0L)
    private val profilesState = mutableStateOf<List<VpnProfile>>(emptyList())
    private val selectedUuidState = mutableStateOf<String?>(null)
    private val connectedSinceState = mutableLongStateOf(0L)
    private val errorState = mutableStateOf<String?>(null)
    private val coreDetailState = mutableStateOf<String?>(null)

    // False until the background profile import/migration thread has
    // finished; connecting before that could start a profile that is
    // about to be deleted/recreated by the migration.
    private val profilesReadyState = mutableStateOf(false)

    private var pendingProfile: VpnProfile? = null
    private var listenersRegistered = false
    private var generation = 0
    private var connectStartedAt = 0L
    private var connectDeadlineAt = 0L
    private var stopRequestedAt = 0L
    private var stopAttempts = 0
    private var lastByteAt = 0L
    private var lastBytesIn = 0L
    private var lastBytesOut = 0L

    private var service: IOpenVPNServiceInternal? = null
    private var bindRequested = false
    private var disconnectPending = false

    private val prefs by lazy { getSharedPreferences("vpn_muse", Context.MODE_PRIVATE) }

    private val connectTimeout = Runnable {
        if (phaseState.value == UiPhase.Connecting) {
            errorState.value = failureMessage("اتصال طول کشید و پاسخی از سرور نیامد؛ دوباره تلاش کنید")
            // The core never got past its first state (e.g. stuck at
            // VPN_GENERATE_CONFIG with no management thread), so a
            // polite stopVPN would never confirm. Force-stop the
            // service and land in a truthful Idle instead of sitting
            // in Stopping forever.
            forceStopWedgedService()
        }
    }

    private val stopCheck: Runnable = Runnable {
        if (phaseState.value != UiPhase.Stopping) return@Runnable
        val level = coreLevelState.value
        if (level == ConnectionStatus.LEVEL_NOTCONNECTED ||
            level == ConnectionStatus.LEVEL_AUTH_FAILED ||
            level == ConnectionStatus.LEVEL_NONETWORK
        ) {
            finishStopped()
        } else if (stopAttempts < 2) {
            stopAttempts++
            requestStopFromService()
            mainHandler.postDelayed(stopCheck, 4000)
        } else {
            // The core never confirmed the stop (wedged service, dead
            // management thread, ...). Force-stop the service and go
            // Idle: the user asked for a disconnect, and a fresh tap
            // must start from a clean service rather than reviving a
            // Connecting state that will never resolve.
            errorState.value = "قطع اتصال پاسخ نداد؛ برای تلاش دوباره دکمه را بزنید"
            forceStopWedgedService()
        }
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            mainHandler.post {
                if (isDestroyed) return@post
                service = try {
                    IOpenVPNServiceInternal.Stub.asInterface(binder)
                } catch (e: Exception) {
                    VpnStatus.logException(e)
                    null
                }
                if (disconnectPending) {
                    disconnectPending = false
                    requestStopFromService()
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            mainHandler.post {
                service = null
                if (phaseState.value == UiPhase.Stopping) {
                    // Process died while stopping: that is a stop.
                    finishStopped()
                }
            }
        }

    }

    private val vpnPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val profile = pendingProfile
            pendingProfile = null
            if (result.resultCode == Activity.RESULT_OK && profile != null) {
                startProfileSafely(profile)
            } else {
                phaseState.value = UiPhase.Idle
                mainHandler.removeCallbacks(connectTimeout)
                if (result.resultCode != Activity.RESULT_OK) {
                    errorState.value = "اجازهٔ VPN داده نشد"
                }
            }
        }

    // Android 13+ hides the foreground-service notification unless
    // POST_NOTIFICATIONS is granted; the app never asked before, so
    // no notification appeared while connecting. Fire-and-forget:
    // never block or delay the connection on the answer.
    private var notificationPermissionAsked = false

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private fun requestNotificationPermissionIfNeeded() {
        if (notificationPermissionAsked) return
        notificationPermissionAsked = true
        try {
            if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(
                    Manifest.permission.POST_NOTIFICATIONS
                )
            }
        } catch (e: Exception) {
            VpnStatus.logException(e)
        }
    }

    private val stateListener = object : VpnStatus.StateListener {
        override fun updateState(
            state: String?,
            logmessage: String?,
            localizedResId: Int,
            level: ConnectionStatus?,
            intent: Intent?,
        ) {
            val lvl = level ?: ConnectionStatus.LEVEL_NOTCONNECTED
            val detail = coreDetailOf(state, logmessage)
            mainHandler.post {
                if (detail != null) coreDetailState.value = detail
                onCoreLevel(lvl)
            }
        }

        override fun setConnectedVPN(uuid: String?) {
            mainHandler.post {
                if (isDestroyed) return@post
                if (!uuid.isNullOrEmpty() && phaseState.value == UiPhase.Idle &&
                    System.currentTimeMillis() - stopRequestedAt < 2500
                ) {
                    // Late callback from the attempt we just
                    // force-stopped; ignore it entirely.
                    return@post
                }
                connectedUuidState.value = uuid
                if (!uuid.isNullOrEmpty() && phaseState.value == UiPhase.Idle &&
                    coreLevelState.value != ConnectionStatus.LEVEL_NOTCONNECTED
                ) {
                    phaseState.value = UiPhase.Connecting
                    scheduleConnectTimeout()
                }
            }
        }
    }

    private val byteCountListener = object : VpnStatus.ByteCountListener {
        override fun updateByteCount(inBytes: Long, outBytes: Long, diffIn: Long, diffOut: Long) {
            mainHandler.post {
                if (isDestroyed) return@post
                val now = System.currentTimeMillis()
                if (lastByteAt > 0 && now > lastByteAt &&
                    phaseState.value != UiPhase.Idle
                ) {
                    val elapsed = (now - lastByteAt).coerceAtLeast(1)
                    rateInState.longValue =
                        ((inBytes - lastBytesIn).coerceAtLeast(0) * 1000 / elapsed)
                    rateOutState.longValue =
                        ((outBytes - lastBytesOut).coerceAtLeast(0) * 1000 / elapsed)
                }
                lastByteAt = now
                lastBytesIn = inBytes
                lastBytesOut = outBytes
                bytesInState.longValue = inBytes
                bytesOutState.longValue = outBytes
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedUuidState.value = prefs.getString("selected_uuid", null)
        connectedSinceState.longValue = prefs.getLong("connected_since", 0L)
        importProfilesIfNeeded()

        setContent {
            MaterialTheme(colorScheme = museDarkColors()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    MuseApp(
                        phase = phaseState.value,
                        coreLevel = coreLevelState.value,
                        profiles = profilesState.value,
                        selectedUuid = selectedUuidState.value,
                        connectedUuid = connectedUuidState.value,
                        bytesIn = bytesInState.longValue,
                        bytesOut = bytesOutState.longValue,
                        rateIn = rateInState.longValue,
                        rateOut = rateOutState.longValue,
                        connectedSince = connectedSinceState.longValue,
                        error = errorState.value,
                        coreDetail = coreDetailState.value,
                        onMainButton = { onMainButton() },
                        onServerTap = { profile -> onServerTap(profile) },
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        registerListenersSafely()
        bindServiceSafely()
        refreshProfiles()
    }

    override fun onStop() {
        unregisterListenersSafely()
        super.onStop()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(connectTimeout)
        mainHandler.removeCallbacks(stopCheck)
        unregisterListenersSafely()
        unbindServiceSafely()
        super.onDestroy()
    }

    // ------------------------------------------------------------------
    // Listeners and service binding — every path guarded. The upstream
    // MinimalUI keeps one persistent binding; v1 created a fresh
    // one-shot ServiceConnection per disconnect tap, which could be
    // left dangling if the :openvpn process died or the activity was
    // recreated before the callback arrived.
    // ------------------------------------------------------------------

    private fun registerListenersSafely() {
        if (listenersRegistered) return
        try {
            VpnStatus.addStateListener(stateListener)
            VpnStatus.addByteCountListener(byteCountListener)
            listenersRegistered = true
        } catch (e: Exception) {
            VpnStatus.logException(e)
        }
    }

    private fun unregisterListenersSafely() {
        if (!listenersRegistered) return
        listenersRegistered = false
        try {
            VpnStatus.removeStateListener(stateListener)
        } catch (e: Exception) {
            VpnStatus.logException(e)
        }
        try {
            VpnStatus.removeByteCountListener(byteCountListener)
        } catch (e: Exception) {
            VpnStatus.logException(e)
        }
    }

    private fun bindServiceSafely() {
        if (bindRequested) return
        try {
            val intent = Intent(this, OpenVPNService::class.java)
            intent.action = OpenVPNService.START_SERVICE
            bindRequested = bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
        } catch (e: Exception) {
            bindRequested = false
            VpnStatus.logException(e)
        }
    }

    private fun unbindServiceSafely() {
        if (!bindRequested) return
        bindRequested = false
        service = null
        try {
            unbindService(serviceConnection)
        } catch (e: Exception) {
            // Already unbound by the system (process death etc.).
            VpnStatus.logException(e)
        }
    }

    // ------------------------------------------------------------------
    // Core state -> UI phase. A local phase is kept so the button
    // always responds even if the core is silent, replaying stale
    // states, or stuck in an unexpected level.
    // ------------------------------------------------------------------

    private fun onCoreLevel(level: ConnectionStatus) {
        if (isDestroyed) return
        coreLevelState.value = level
        val now = System.currentTimeMillis()
        when (level) {
            ConnectionStatus.LEVEL_CONNECTED -> {
                if ((phaseState.value == UiPhase.Stopping ||
                        phaseState.value == UiPhase.Idle) &&
                    now - stopRequestedAt < 2500
                ) {
                    // Stale replay right after a stop/force-stop; a
                    // genuine new connection cannot reach Connected
                    // this fast, and the stop check / fresh attempt
                    // will surface the truthful state.
                    return
                }
                mainHandler.removeCallbacks(connectTimeout)
                mainHandler.removeCallbacks(stopCheck)
                phaseState.value = UiPhase.Connected
                errorState.value = null
                if (connectedSinceState.longValue == 0L) {
                    connectedSinceState.longValue = now
                    prefs.edit().putLong("connected_since", now).apply()
                }
            }
            ConnectionStatus.LEVEL_CONNECTING_SERVER_REPLIED,
            ConnectionStatus.LEVEL_CONNECTING_NO_SERVER_REPLY_YET,
            ConnectionStatus.LEVEL_START,
            ConnectionStatus.LEVEL_VPNPAUSED,
            ConnectionStatus.LEVEL_WAITING_FOR_USER_INPUT -> {
                if (phaseState.value == UiPhase.Idle &&
                    now - stopRequestedAt < 2500
                ) {
                    // Queued stale state from the attempt we just
                    // force-stopped; do not resurrect Connecting.
                    return
                }
                if (phaseState.value != UiPhase.Stopping &&
                    phaseState.value != UiPhase.Connected
                ) {
                    if (phaseState.value != UiPhase.Connecting) {
                        connectStartedAt = now
                    }
                    phaseState.value = UiPhase.Connecting
                    scheduleConnectTimeout()
                }
            }
            ConnectionStatus.LEVEL_NOTCONNECTED -> {
                if (phaseState.value == UiPhase.Connecting &&
                    now - connectStartedAt < 4000
                ) {
                    // Stale replay immediately after tapping connect.
                    return
                }
                val wasConnecting = phaseState.value == UiPhase.Connecting
                finishStopped()
                if (wasConnecting) {
                    // The core gave up before Connected (and the user
                    // did not cancel: that path goes through Stopping).
                    // Surface the last core state so the failure is
                    // diagnosable from a screenshot.
                    errorState.value = failureMessage("اتصال ناموفق بود")
                }
            }
            ConnectionStatus.LEVEL_AUTH_FAILED -> {
                finishStopped()
                errorState.value = failureMessage("خطا در احراز هویت سرور")
            }
            ConnectionStatus.LEVEL_NONETWORK -> {
                finishStopped()
                errorState.value = failureMessage("شبکه در دسترس نیست")
            }
            ConnectionStatus.UNKNOWN_LEVEL -> Unit
        }
    }

    private fun failureMessage(base: String): String {
        val detail = coreDetailState.value?.takeIf { it.isNotBlank() }
        return if (detail == null) base else base + "\nجزئیات هسته: " + detail
    }

    // Short, credential-free exception summary for the error line, so
    // a synchronous start failure is diagnosable from a screenshot
    // instead of hiding behind a generic message.
    private fun exceptionDetail(e: Exception): String {
        val name = e.javaClass.simpleName
        val message = e.message?.trim()?.takeIf { it.isNotEmpty() }
        val combined = if (message == null) name else name + ": " + message
        return combined.take(140)
    }

    private fun finishStopped() {
        mainHandler.removeCallbacks(connectTimeout)
        mainHandler.removeCallbacks(stopCheck)
        disconnectPending = false
        phaseState.value = UiPhase.Idle
        connectedUuidState.value = null
        connectedSinceState.longValue = 0L
        rateInState.longValue = 0L
        rateOutState.longValue = 0L
        prefs.edit().remove("connected_since").apply()
    }

    private fun scheduleConnectTimeout() {
        // Absolute deadline per attempt. Core state updates while
        // Connecting call this repeatedly; the old version pushed the
        // timeout 45s further out on every call, so a stuck
        // connection spun forever and never reported an error.
        val now = System.currentTimeMillis()
        if (connectDeadlineAt <= now) {
            connectDeadlineAt = now + 45000
        }
        mainHandler.removeCallbacks(connectTimeout)
        mainHandler.postDelayed(connectTimeout, connectDeadlineAt - now)
    }

    // ------------------------------------------------------------------
    // Profile import (first run, idempotent) + one-time migration.
    //
    // Iteration 3: several bundled configs carry a CA certificate and
    // inline username/password but no client private key. ConfigParser
    // marks those TYPE_USERPASS_CERTIFICATES and checkProfile() then
    // rejects them as missing_certificates, so they could never even
    // try to connect — while the official OpenVPN app connects to the
    // same servers with username/password only. normalizeKeylessProfile
    // downgrades exactly that shape to TYPE_USERPASS (auth-user-pass +
    // <ca> in the generated config). Profiles imported by older
    // versions already exist on the device and the name-based import
    // would skip them forever, so profiles_version < 3 removes and
    // re-imports all bundled profiles once, preserving the selected
    // server by display name (UUIDs change on re-import).
    // ------------------------------------------------------------------

    private fun normalizeKeylessProfile(profile: VpnProfile) {
        val certType = profile.mAuthenticationType == VpnProfile.TYPE_USERPASS_CERTIFICATES ||
            profile.mAuthenticationType == VpnProfile.TYPE_CERTIFICATES
        if (certType &&
            profile.mClientKeyFilename.isNullOrEmpty() &&
            !profile.mUsername.isNullOrEmpty() &&
            !profile.mPassword.isNullOrEmpty()
        ) {
            profile.mAuthenticationType = VpnProfile.TYPE_USERPASS
            profile.mClientCertFilename = null
            // mCaFilename is intentionally kept: the generated config
            // still embeds <ca> next to auth-user-pass.
        }
    }

    private fun importProfilesIfNeeded() {
        val appContext = applicationContext
        Thread {
            try {
                val pm = ProfileManager.getInstance(appContext)
                val needsMigration = prefs.getInt("profiles_version", 0) < 3
                var selectedName: String? = prefs.getString("selected_name", null)
                if (needsMigration) {
                    if (selectedName.isNullOrEmpty()) {
                        val selectedUuid = prefs.getString("selected_uuid", null)
                        if (!selectedUuid.isNullOrEmpty()) {
                            selectedName = MUSE_SERVERS.firstNotNullOfOrNull { server ->
                                pm.getProfileByName(server.displayName)
                                    ?.takeIf { it.uuidString == selectedUuid }
                                    ?.name
                            }
                        }
                    }
                    if (!selectedName.isNullOrEmpty()) {
                        // Persist before removal so a crash mid-migration
                        // can still restore the selection by name.
                        prefs.edit().putString("selected_name", selectedName).apply()
                    }
                    for (server in MUSE_SERVERS) {
                        val existing = pm.getProfileByName(server.displayName)
                        if (existing != null) {
                            pm.removeProfile(appContext, existing)
                        }
                    }
                }
                var changed = false
                for (server in MUSE_SERVERS) {
                    if (pm.getProfileByName(server.displayName) == null) {
                        try {
                            val parser = ConfigParser()
                            appContext.assets.open("kfz_profiles/" + server.asset).use { input ->
                                parser.parseConfig(InputStreamReader(input, Charsets.UTF_8))
                            }
                            val profile = parser.convertProfile()
                            profile.mName = server.displayName
                            normalizeKeylessProfile(profile)
                            pm.addProfile(profile)
                            changed = true
                        } catch (e: Exception) {
                            VpnStatus.logException("VPN MUSE import failed: " + server.asset, e)
                        }
                    }
                }
                if (changed) pm.saveProfileList(appContext)
                if (needsMigration) {
                    val restored: VpnProfile? =
                        selectedName?.let { pm.getProfileByName(it) }
                    val editor = prefs.edit().putInt("profiles_version", 3)
                    if (restored != null) {
                        editor.putString("selected_uuid", restored.uuidString)
                        editor.putString("selected_name", restored.name)
                    }
                    editor.apply()
                    if (restored != null) {
                        val restoredUuid = restored.uuidString
                        mainHandler.post {
                            if (!isDestroyed) selectedUuidState.value = restoredUuid
                        }
                    }
                }
            } catch (e: Exception) {
                VpnStatus.logException("VPN MUSE import failed", e)
            }
            // Always release the connect gate, even if import failed:
            // a permanently blocked connect button would be worse.
            mainHandler.post {
                if (!isDestroyed) {
                    profilesReadyState.value = true
                    refreshProfiles()
                }
            }
        }.start()
    }

    private fun refreshProfiles() {
        try {
            val pm = ProfileManager.getInstance(applicationContext)
            val loaded: List<VpnProfile> =
                MUSE_SERVERS.mapNotNull { server -> pm.getProfileByName(server.displayName) }
            profilesState.value = loaded
            // Heal a stale selected UUID (e.g. after the profile
            // migration re-imported profiles with fresh UUIDs) by
            // falling back to the persisted display name.
            if (loaded.none { it.uuidString == selectedUuidState.value }) {
                val byName = prefs.getString("selected_name", null)
                    ?.let { name -> loaded.firstOrNull { it.name == name } }
                if (byName != null) {
                    selectedUuidState.value = byName.uuidString
                    prefs.edit().putString("selected_uuid", byName.uuidString).apply()
                }
            }
        } catch (e: Exception) {
            VpnStatus.logException(e)
        }
    }

    // ------------------------------------------------------------------
    // Connect / switch / disconnect
    // ------------------------------------------------------------------

    private fun onMainButton() {
        // The button must ALWAYS respond, whatever the core last said.
        when (phaseState.value) {
            UiPhase.Connecting, UiPhase.Connected, UiPhase.Stopping -> disconnectInternal()
            UiPhase.Idle -> {
                val profile = currentSelectedProfile() ?: profilesState.value.firstOrNull()
                if (profile != null) {
                    connectTo(profile)
                } else {
                    errorState.value = "سرورها هنوز آماده نشده‌اند؛ چند لحظه صبر کنید"
                    refreshProfiles()
                }
            }
        }
    }

    private fun onServerTap(profile: VpnProfile) {
        val activeUuid = connectedUuidState.value ?: selectedUuidState.value
        val isSame = profile.uuidString == activeUuid
        if (isSame && phaseState.value != UiPhase.Idle) {
            disconnectInternal()
        } else {
            connectTo(profile)
        }
    }

    private fun currentSelectedProfile(): VpnProfile? {
        val profiles = profilesState.value
        return profiles.firstOrNull { it.uuidString == connectedUuidState.value }
            ?: profiles.firstOrNull { it.uuidString == selectedUuidState.value }
    }

    private fun connectTo(profile: VpnProfile) {
        if (!profilesReadyState.value) {
            // Import/migration still running on its background thread;
            // starting now could race a profile being recreated.
            errorState.value = "در حال آماده‌سازی سرورها؛ چند لحظه صبر کنید"
            return
        }
        requestNotificationPermissionIfNeeded()
        generation++
        selectedUuidState.value = profile.uuidString
        prefs.edit()
            .putString("selected_uuid", profile.uuidString)
            .putString("selected_name", profile.name)
            .apply()
        errorState.value = null
        coreDetailState.value = null

        // The core's own sanity check (LaunchVPN does this too).
        // Keyless username/password profiles were downgraded to
        // TYPE_USERPASS at import time and pass; anything still
        // failing here is genuinely unusable and gets a clear
        // message instead of dying inside the native process.
        val check = try {
            profile.checkProfile(this)
        } catch (e: Exception) {
            VpnStatus.logException(e)
            R.string.config_error_found
        }
        if (check != R.string.no_error_found) {
            phaseState.value = UiPhase.Idle
            errorState.value = if (check == R.string.missing_certificates &&
                profile.mClientKeyFilename.isNullOrEmpty()
            ) {
                "این سرور کلید خصوصی ندارد و قابل اتصال نیست"
            } else {
                "کانفیگ این سرور کامل نیست و قابل اتصال نیست"
            }
            return
        }

        phaseState.value = UiPhase.Connecting
        connectStartedAt = System.currentTimeMillis()
        connectDeadlineAt = 0L
        scheduleConnectTimeout()

        try {
            val prepareIntent = VpnService.prepare(this)
            if (prepareIntent != null) {
                pendingProfile = profile
                vpnPermissionLauncher.launch(prepareIntent)
            } else {
                startProfileSafely(profile)
            }
        } catch (e: Exception) {
            VpnStatus.logException(e)
            mainHandler.removeCallbacks(connectTimeout)
            phaseState.value = UiPhase.Idle
            errorState.value = "شروع اتصال ناموفق بود: " + exceptionDetail(e)
        }
    }

    private fun startProfileSafely(profile: VpnProfile) {
        try {
            VPNLaunchHelper.startOpenVpn(profile, baseContext, "VPN MUSE", true)
        } catch (e: Exception) {
            // Includes ForegroundServiceStartNotAllowedException and
            // any native-library problem surfaced synchronously.
            VpnStatus.logException(e)
            mainHandler.removeCallbacks(connectTimeout)
            phaseState.value = UiPhase.Idle
            errorState.value = "شروع اتصال ناموفق بود: " + exceptionDetail(e)
        }
    }

    private fun disconnectInternal(preserveError: Boolean = false) {
        generation++
        if (!preserveError) errorState.value = null
        phaseState.value = UiPhase.Stopping
        stopRequestedAt = System.currentTimeMillis()
        stopAttempts = 0
        mainHandler.removeCallbacks(connectTimeout)
        try {
            ProfileManager.setConnectedVpnProfileDisconnected(this)
        } catch (e: Exception) {
            VpnStatus.logException(e)
        }
        requestStopFromService()
        mainHandler.removeCallbacks(stopCheck)
        mainHandler.postDelayed(stopCheck, 4000)
    }

    private fun requestStopFromService() {
        val current = service
        if (current != null) {
            try {
                val accepted = current.stopVPN(false)
                if (!accepted) {
                    // Management thread not up (yet/anymore). Keep the
                    // pending flag so a fresh binder retries, and let
                    // the stop check escalate if nothing confirms.
                    disconnectPending = true
                }
            } catch (e: Exception) {
                // DeadObjectException/RemoteException from a dying
                // :openvpn process lands here — never crash the UI.
                VpnStatus.logException(e)
                service = null
                disconnectPending = true
                forceStopFallback()
            }
        } else {
            disconnectPending = true
            if (!bindRequested) {
                bindServiceSafely()
                if (!bindRequested) forceStopFallback()
            }
        }
    }

    // Terminal cleanup for a wedged attempt: the service is destroyed
    // (unbind + stopService via forceStopFallback, which also rebinds
    // afterwards so state keeps flowing) and the UI ends truthfully
    // Idle, so the next tap starts a clean service. The current
    // errorState is preserved for the user to read/screenshot.
    private fun forceStopWedgedService() {
        generation++
        stopRequestedAt = System.currentTimeMillis()
        mainHandler.removeCallbacks(connectTimeout)
        mainHandler.removeCallbacks(stopCheck)
        disconnectPending = false
        pendingProfile = null
        try {
            ProfileManager.setConnectedVpnProfileDisconnected(this)
        } catch (e: Exception) {
            VpnStatus.logException(e)
        }
        forceStopFallback()
        finishStopped()
    }

    private fun forceStopFallback() {
        // Last resort when the binder is dead or unreachable: ask
        // Android to destroy the service (its onDestroy stops the
        // management thread), then rebind so state keeps flowing.
        try {
            unbindServiceSafely()
            val intent = Intent(this, OpenVPNService::class.java)
            intent.action = OpenVPNService.START_SERVICE
            stopService(intent)
        } catch (e: Exception) {
            VpnStatus.logException(e)
        }
        mainHandler.postDelayed({
            if (!isDestroyed) bindServiceSafely()
        }, 1500)
    }
}

// ----------------------------------------------------------------------
// UI — dark navy, glowing blue rings, Persian RTL. Written from
// scratch to match the reference screenshots' visual style.
// ----------------------------------------------------------------------

private fun museDarkColors() = darkColorScheme(
    primary = GlowBlue,
    onPrimary = Color.White,
    background = BgBottom,
    onBackground = TextMain,
    surface = Panel,
    onSurface = TextMain,
    surfaceVariant = PanelSoft,
    onSurfaceVariant = TextSoft,
    error = Red,
)

@Composable
private fun MuseApp(
    phase: UiPhase,
    coreLevel: ConnectionStatus,
    profiles: List<VpnProfile>,
    selectedUuid: String?,
    connectedUuid: String?,
    bytesIn: Long,
    bytesOut: Long,
    rateIn: Long,
    rateOut: Long,
    connectedSince: Long,
    error: String?,
    coreDetail: String?,
    onMainButton: () -> Unit,
    onServerTap: (VpnProfile) -> Unit,
) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var showServers by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }

    BackHandler(enabled = showServers || showAbout || showLog) {
        showServers = false
        showAbout = false
        showLog = false
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(320.dp),
                drawerContainerColor = Color(0xFF081426),
                drawerContentColor = TextMain,
            ) {
                DrawerContent(
                    onHome = { scope.launch { drawerState.close() } },
                    onServers = {
                        scope.launch { drawerState.close() }
                        showServers = true
                    },
                    onAbout = {
                        scope.launch { drawerState.close() }
                        showAbout = true
                    },
                )
            }
        },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            HomeContent(
                phase = phase,
                coreLevel = coreLevel,
                profiles = profiles,
                selectedUuid = selectedUuid,
                connectedUuid = connectedUuid,
                bytesIn = bytesIn,
                bytesOut = bytesOut,
                rateIn = rateIn,
                rateOut = rateOut,
                connectedSince = connectedSince,
                error = error,
                coreDetail = coreDetail,
                onMenu = { scope.launch { drawerState.open() } },
                onMainButton = onMainButton,
                onSelectedRow = { showServers = true },
                onLogClick = { showLog = true },
            )
            if (showServers) {
                ServerListOverlay(
                    phase = phase,
                    profiles = profiles,
                    selectedUuid = selectedUuid,
                    connectedUuid = connectedUuid,
                    onClose = { showServers = false },
                    onServerTap = { profile ->
                        showServers = false
                        onServerTap(profile)
                    },
                )
            }
            if (showLog) {
                LogOverlay(onClose = { showLog = false })
            }
        }
    }

    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            containerColor = Panel,
            titleContentColor = TextMain,
            textContentColor = TextSoft,
            title = { Text("VPN MUSE") },
            text = {
                Text(
                    "نسخهٔ ۱.۳\n" +
                        "اتصال امن با سرورهای OpenVPN؛ با یک لمس وصل شوید و با لمس سرور دیگر جابه‌جا شوید.\n\n" +
                        "هستهٔ اتصال بر پایهٔ پروژهٔ متن‌باز ics-openvpn (مجوز GPLv2) است."
                )
            },
            confirmButton = {
                TextButton(onClick = { showAbout = false }) { Text("بستن") }
            },
        )
    }
}

@Composable
private fun DrawerContent(
    onHome: () -> Unit,
    onServers: () -> Unit,
    onAbout: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 22.dp, vertical = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ShieldIcon(color = Gold, modifier = Modifier.size(58.dp))
        Spacer(Modifier.height(12.dp))
        Text("VPN MUSE", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = TextMain)
        Spacer(Modifier.height(4.dp))
        Text("ابزارهای امن شبکه", fontSize = 13.sp, color = TextSoft)
        Spacer(Modifier.height(26.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(LineBlue.copy(alpha = 0.45f))
        )
        Spacer(Modifier.height(18.dp))

        NavigationDrawerItem(
            label = { Text("خانه", fontSize = 16.sp) },
            selected = true,
            onClick = onHome,
            icon = { MiniGlyph("⌂", GlowBlue) },
            colors = NavigationDrawerItemDefaults.colors(
                selectedContainerColor = Color(0xFF12365E),
                selectedTextColor = TextMain,
                selectedIconColor = BrightBlue,
                unselectedTextColor = TextSoft,
            ),
            modifier = Modifier.height(58.dp),
        )
        Spacer(Modifier.height(8.dp))
        NavigationDrawerItem(
            label = { Text("انتخاب سرور", fontSize = 16.sp) },
            selected = false,
            onClick = onServers,
            icon = { MiniGlyph("◎", TextSoft) },
            colors = NavigationDrawerItemDefaults.colors(
                unselectedContainerColor = Color.Transparent,
                unselectedTextColor = TextSoft,
            ),
            modifier = Modifier.height(58.dp),
        )
        Spacer(Modifier.height(8.dp))
        NavigationDrawerItem(
            label = { Text("دربارهٔ برنامه", fontSize = 16.sp) },
            selected = false,
            onClick = onAbout,
            icon = { MiniGlyph("ⓘ", TextSoft) },
            colors = NavigationDrawerItemDefaults.colors(
                unselectedContainerColor = Color.Transparent,
                unselectedTextColor = TextSoft,
            ),
            modifier = Modifier.height(58.dp),
        )

        Spacer(Modifier.weight(1f))
        Text("نسخهٔ ۱.۳", fontSize = 12.sp, color = TextSoft)
    }
}

@Composable
private fun HomeContent(
    phase: UiPhase,
    coreLevel: ConnectionStatus,
    profiles: List<VpnProfile>,
    selectedUuid: String?,
    connectedUuid: String?,
    bytesIn: Long,
    bytesOut: Long,
    rateIn: Long,
    rateOut: Long,
    connectedSince: Long,
    error: String?,
    coreDetail: String?,
    onMenu: () -> Unit,
    onMainButton: () -> Unit,
    onSelectedRow: () -> Unit,
    onLogClick: () -> Unit,
) {
    val connectedProfile = profiles.firstOrNull { it.uuidString == connectedUuid }
    val selectedProfile = connectedProfile
        ?: profiles.firstOrNull { it.uuidString == selectedUuid }
        ?: profiles.firstOrNull()
    val selectedServer = MUSE_SERVERS.firstOrNull { it.displayName == selectedProfile?.name }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(phase) {
        while (phase == UiPhase.Connected) {
            nowMs = System.currentTimeMillis()
            delay(1000)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(BgTop, BgBottom))
            )
    ) {
        BottomDots(modifier = Modifier.align(Alignment.BottomCenter))

        // Fixed header (menu, log button, title, version) OUTSIDE
        // the scrollable area: in v1.2 the whole column scrolled
        // and the user could not find the menu / log buttons.
        // Only the lower part scrolls now, as a fallback.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(10.dp))
            Box(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable { onMenu() },
                    contentAlignment = Alignment.Center,
                ) {
                    MenuIcon()
                }
                // Log viewer entry, opposite the menu button.
                // Deliberately prominent: it is the diagnosis path.
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .clip(RoundedCornerShape(12.dp))
                        .background(PanelSoft.copy(alpha = 0.88f))
                        .border(1.dp, LineBlue, RoundedCornerShape(12.dp))
                        .clickable { onLogClick() }
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "لاگ",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = BrightBlue,
                    )
                }
            }

            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = BrightBlue)) { append("VPN ") }
                    withStyle(SpanStyle(color = TextMain)) { append("MUSE") }
                },
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                style = TextStyle(
                    shadow = androidx.compose.ui.graphics.Shadow(
                        color = GlowBlue.copy(alpha = 0.85f),
                        blurRadius = 22f,
                    )
                ),
            )
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .width(160.dp)
                    .height(2.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color.Transparent, BrightBlue, Color.Transparent)
                        )
                    )
            )
            Spacer(Modifier.height(4.dp))
            // Visible without scrolling, so the installed version
            // can be confirmed from any screenshot.
            Text("نسخهٔ ۱.۳", fontSize = 12.sp, color = TextSoft)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
            Spacer(Modifier.height(12.dp))

            PowerButton(phase = phase, onClick = onMainButton)

            Spacer(Modifier.height(12.dp))
            Text(
                text = when (phase) {
                    UiPhase.Connected -> "متصل است"
                    UiPhase.Connecting -> "در حال اتصال…"
                    UiPhase.Stopping -> "در حال قطع اتصال…"
                    UiPhase.Idle -> "وصل نیست"
                },
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                color = when (phase) {
                    UiPhase.Connected -> Green
                    UiPhase.Idle -> BrightBlue
                    else -> BrightBlue
                },
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = when {
                    error != null -> error
                    phase == UiPhase.Connected -> {
                        val name = connectedProfile?.name ?: selectedProfile?.name ?: ""
                        val duration =
                            if (connectedSince > 0) formatDuration(nowMs - connectedSince) else "۰۰:۰۰"
                        "متصل به $name  •  $duration"
                    }
                    phase == UiPhase.Connecting -> "برای لغو اتصال، دکمه را بزن"
                    phase == UiPhase.Stopping -> "چند لحظه صبر کن"
                    coreLevel == ConnectionStatus.LEVEL_VPNPAUSED -> "اتصال موقتاً متوقف است"
                    profiles.isEmpty() -> "در حال آماده‌سازی سرورها…"
                    else -> "برای وصل شدن، دکمه رو بزن"
                },
                fontSize = 13.sp,
                color = if (error != null) Red else TextSoft,
                textAlign = TextAlign.Center,
            )

            if (phase == UiPhase.Connecting && !coreDetail.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = coreDetail ?: "",
                    fontSize = 11.sp,
                    color = TextSoft,
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSelectedRow() }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(if (phase == UiPhase.Connected) Green else GlowBlue)
                )
                Spacer(Modifier.width(8.dp))
                Text("انتخاب‌شده", fontSize = 15.sp, color = TextSoft)
                Spacer(Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(20.dp)
                        .background(LineBlue)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = ((selectedServer?.flag ?: "🌐") + "  " +
                        (selectedProfile?.name ?: "در حال آماده‌سازی")),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = BrightBlue,
                )
                Spacer(Modifier.width(8.dp))
                Text("‹", fontSize = 24.sp, color = BrightBlue)
            }

            Spacer(Modifier.height(10.dp))
            val showTraffic = phase == UiPhase.Connected || phase == UiPhase.Connecting
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                TrafficCard(
                    title = "دانلود",
                    bytes = if (showTraffic) bytesIn else 0L,
                    rate = if (showTraffic) rateIn else 0L,
                    down = true,
                    modifier = Modifier.weight(1f),
                )
                TrafficCard(
                    title = "آپلود",
                    bytes = if (showTraffic) bytesOut else 0L,
                    rate = if (showTraffic) rateOut else 0L,
                    down = false,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(10.dp))
            FeatureCard()
            Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun PowerButton(phase: UiPhase, onClick: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "rings")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "rotation",
    )
    val pulse by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )

    val ringColor = when (phase) {
        UiPhase.Connected -> Green
        UiPhase.Stopping -> Gold
        else -> GlowBlue
    }

    Box(
        modifier = Modifier
            .size(218.dp)
            .clip(CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension / 2f

            // Soft outer glow.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ringColor.copy(alpha = 0.20f * pulse),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = maxR,
                ),
                radius = maxR,
                center = center,
            )
            // Concentric rings, like the reference.
            val rings = listOf(
                Triple(0.99f, 2f, 0.16f),
                Triple(0.94f, 5f, 0.28f),
                Triple(0.885f, 10f, 0.42f),
                Triple(0.825f, 3f, 0.95f),
                Triple(0.79f, 14f, 0.30f),
            )
            for ((fraction, width, alpha) in rings) {
                drawCircle(
                    color = ringColor.copy(alpha = alpha),
                    radius = maxR * fraction,
                    center = center,
                    style = Stroke(width = width),
                )
            }
            // Bright arc travelling on the main ring.
            drawArc(
                color = BrightBlue.copy(alpha = 0.95f),
                startAngle = if (phase == UiPhase.Connecting) rotation else 18f,
                sweepAngle = if (phase == UiPhase.Connecting) 105f else 62f,
                useCenter = false,
                topLeft = Offset(center.x - maxR * 0.825f, center.y - maxR * 0.825f),
                size = Size(maxR * 1.65f, maxR * 1.65f),
                style = Stroke(width = 5f, cap = StrokeCap.Round),
            )
            // Inner disc.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF10233C), Color(0xFF050D1A)),
                    center = center,
                    radius = maxR * 0.76f,
                ),
                radius = maxR * 0.76f,
                center = center,
            )
            drawCircle(
                color = LineBlue.copy(alpha = 0.65f),
                radius = maxR * 0.76f,
                center = center,
                style = Stroke(width = 1.5f),
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            PowerIcon(
                color = if (phase == UiPhase.Connected) Green else BrightBlue,
                modifier = Modifier.size(56.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = when (phase) {
                    UiPhase.Connected -> "قطع اتصال"
                    UiPhase.Connecting -> "لغو اتصال"
                    UiPhase.Stopping -> "در حال قطع"
                    UiPhase.Idle -> "اتصال"
                },
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = if (phase == UiPhase.Connected) Green else BrightBlue,
            )
        }
    }
}

@Composable
private fun TrafficCard(
    title: String,
    bytes: Long,
    rate: Long,
    down: Boolean,
    modifier: Modifier = Modifier,
) {
    val (number, unit) = formatBytesParts(bytes)
    Box(
        modifier = modifier
            .height(108.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Panel.copy(alpha = 0.88f))
            .border(1.dp, LineBlue.copy(alpha = 0.75f), RoundedCornerShape(24.dp))
            .padding(12.dp),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Text(title, fontSize = 13.sp, color = TextSoft)
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF102A47))
                        .border(1.dp, LineBlue, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    ArrowIcon(down = down, color = BrightBlue, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = number,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = BrightBlue,
                )
                Spacer(Modifier.width(5.dp))
                Text(unit, fontSize = 14.sp, color = TextSoft)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = formatRate(rate),
                fontSize = 12.sp,
                color = TextSoft,
            )
        }
    }
}

@Composable
private fun FeatureCard() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Panel.copy(alpha = 0.88f))
            .border(1.dp, LineBlue.copy(alpha = 0.65f), RoundedCornerShape(24.dp))
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FeatureItem("امن", "رمزگذاری‌شده", FeatureKind.Shield, Modifier.weight(1f))
        FeatureDivider()
        FeatureItem("سریع", "بهینه", FeatureKind.Bolt, Modifier.weight(1f))
        FeatureDivider()
        FeatureItem("پایدار", "قابل‌اعتماد", FeatureKind.Wifi, Modifier.weight(1f))
    }
}

private enum class FeatureKind { Shield, Bolt, Wifi }

@Composable
private fun FeatureItem(
    title: String,
    subtitle: String,
    kind: FeatureKind,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        when (kind) {
            FeatureKind.Shield -> ShieldIcon(BrightBlue, Modifier.size(28.dp))
            FeatureKind.Bolt -> BoltIcon(BrightBlue, Modifier.size(28.dp))
            FeatureKind.Wifi -> WifiIcon(BrightBlue, Modifier.size(28.dp))
        }
        Spacer(Modifier.height(5.dp))
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextMain)
        Spacer(Modifier.height(3.dp))
        Text(subtitle, fontSize = 11.sp, color = TextSoft)
    }
}

@Composable
private fun FeatureDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(48.dp)
            .background(LineBlue.copy(alpha = 0.55f))
    )
}

@Composable
private fun ServerListOverlay(
    phase: UiPhase,
    profiles: List<VpnProfile>,
    selectedUuid: String?,
    connectedUuid: String?,
    onClose: () -> Unit,
    onServerTap: (VpnProfile) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = BgBottom.copy(alpha = 0.98f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp),
        ) {
            Spacer(Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "انتخاب سرور",
                    fontSize = 25.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextMain,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(PanelSoft)
                        .border(1.dp, LineBlue, CircleShape)
                        .clickable { onClose() },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("✕", fontSize = 19.sp, color = TextMain)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "روی هر سرور بزنید تا وصل شوید یا سرور عوض شود",
                fontSize = 13.sp,
                color = TextSoft,
            )
            Spacer(Modifier.height(20.dp))

            if (profiles.isEmpty()) {
                Text("در حال آماده‌سازی سرورها…", color = TextSoft)
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(profiles, key = { it.uuidString }) { profile ->
                        val server = MUSE_SERVERS.firstOrNull { it.displayName == profile.name }
                        val isActive = phase == UiPhase.Connected &&
                            profile.uuidString == connectedUuid
                        val isSelected = profile.uuidString == selectedUuid || isActive
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(
                                    if (isActive) Color(0xFF0D2E2A)
                                    else if (isSelected) Color(0xFF12365E)
                                    else Panel
                                )
                                .border(
                                    1.dp,
                                    if (isActive) Green.copy(alpha = 0.75f)
                                    else if (isSelected) GlowBlue
                                    else LineBlue.copy(alpha = 0.6f),
                                    RoundedCornerShape(22.dp),
                                )
                                .clickable { onServerTap(profile) }
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(server?.flag ?: "🌐", fontSize = 31.sp)
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    profile.name,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextMain,
                                )
                                Text(
                                    when {
                                        isActive -> "سرور فعال"
                                        isSelected -> "انتخاب‌شده"
                                        else -> "برای اتصال لمس کنید"
                                    },
                                    fontSize = 12.sp,
                                    color = if (isActive) Green else TextSoft,
                                )
                            }
                            if (isActive) {
                                Text("● متصل", color = Green, fontWeight = FontWeight.Bold)
                            } else {
                                Text("‹", fontSize = 28.sp, color = BrightBlue)
                            }
                        }
                    }
                    item { Spacer(Modifier.height(28.dp)) }
                }
            }
        }
    }
}

// ----------------------------------------------------------------------
// In-app core log viewer. The log buffer lives in VpnStatus and is
// fed cross-process by the application-level StatusListener, so the
// UI process can read the native core's own log lines — the only way
// to see why a connection wedges (e.g. stuck at VPN_GENERATE_CONFIG)
// without adb. Lines mentioning passwords are dropped before display
// or copy as a safety filter, even though upstream does not log
// credentials.
// ----------------------------------------------------------------------

private fun readLogLines(context: Context): List<String> {
    return try {
        VpnStatus.getlogbuffer()
            .mapNotNull { item ->
                try {
                    item.getString(context)
                } catch (e: Exception) {
                    null
                }
            }
            .filter { line -> !line.contains("password", ignoreCase = true) }
            .takeLast(80)
    } catch (e: Exception) {
        emptyList()
    }
}

@Composable
private fun LogOverlay(onClose: () -> Unit) {
    val context = LocalContext.current
    var lines by remember { mutableStateOf<List<String>>(emptyList()) }
    var copied by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    // Poll once a second while open; the effect is cancelled when the
    // overlay leaves composition.
    LaunchedEffect(Unit) {
        while (true) {
            lines = readLogLines(context)
            delay(1000)
        }
    }
    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) {
            try {
                listState.scrollToItem(lines.lastIndex)
            } catch (e: Exception) {
                // List not laid out yet; next refresh retries.
            }
        }
    }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = BgBottom.copy(alpha = 0.98f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp),
        ) {
            Spacer(Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "لاگ اتصال",
                    fontSize = 25.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextMain,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(PanelSoft)
                        .border(1.dp, LineBlue, RoundedCornerShape(12.dp))
                        .clickable {
                            try {
                                val clipboard = context.getSystemService(
                                    Context.CLIPBOARD_SERVICE
                                ) as ClipboardManager
                                clipboard.setPrimaryClip(
                                    ClipData.newPlainText(
                                        "VPN MUSE log",
                                        lines.joinToString("\n"),
                                    )
                                )
                                copied = true
                            } catch (e: Exception) {
                                // Clipboard unavailable; leave the
                                // button label unchanged.
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (copied) "کپی شد" else "کپی لاگ",
                        fontSize = 13.sp,
                        color = if (copied) Green else BrightBlue,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(PanelSoft)
                        .border(1.dp, LineBlue, CircleShape)
                        .clickable { onClose() },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("✕", fontSize = 19.sp, color = TextMain)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "آخرین خط‌های لاگ هسته؛ برای عیب‌یابی اسکرین‌شات بگیرید یا کپی کنید",
                fontSize = 13.sp,
                color = TextSoft,
            )
            Spacer(Modifier.height(14.dp))

            if (lines.isEmpty()) {
                Text("لاگی ثبت نشده است", color = TextSoft)
            } else {
                // Log text is English/technical: force LTR inside the
                // RTL chrome so lines read and wrap correctly.
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Ltr
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Panel.copy(alpha = 0.88f))
                            .border(
                                1.dp,
                                LineBlue.copy(alpha = 0.65f),
                                RoundedCornerShape(16.dp),
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        items(lines) { line ->
                            Text(
                                text = line,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = TextSoft,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 1.dp),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

// ----------------------------------------------------------------------
// Small hand-drawn icons (no icon-font dependency, nothing copied).
// ----------------------------------------------------------------------

@Composable
private fun MiniGlyph(text: String, color: Color) {
    Text(text, fontSize = 23.sp, color = color, textAlign = TextAlign.Center)
}

@Composable
private fun MenuIcon() {
    Canvas(modifier = Modifier.size(28.dp)) {
        val y1 = size.height * 0.28f
        val y2 = size.height * 0.50f
        val y3 = size.height * 0.72f
        for (y in listOf(y1, y2, y3)) {
            drawLine(
                color = TextMain,
                start = Offset(size.width * 0.12f, y),
                end = Offset(size.width * 0.88f, y),
                strokeWidth = 3.2f,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun PowerIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = size.minDimension * 0.075f
        val inset = size.minDimension * 0.16f
        drawArc(
            color = color,
            startAngle = -52f,
            sweepAngle = 284f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(size.width - inset * 2, size.height - inset * 2),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawLine(
            color = color,
            start = Offset(size.width / 2f, size.height * 0.08f),
            end = Offset(size.width / 2f, size.height * 0.48f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun ArrowIcon(down: Boolean, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val top = size.height * 0.16f
        val bottom = size.height * 0.84f
        val head = size.width * 0.28f
        if (down) {
            drawLine(color, Offset(cx, top), Offset(cx, bottom), 3.4f, StrokeCap.Round)
            drawLine(color, Offset(cx - head, bottom - head), Offset(cx, bottom), 3.4f, StrokeCap.Round)
            drawLine(color, Offset(cx + head, bottom - head), Offset(cx, bottom), 3.4f, StrokeCap.Round)
        } else {
            drawLine(color, Offset(cx, bottom), Offset(cx, top), 3.4f, StrokeCap.Round)
            drawLine(color, Offset(cx - head, top + head), Offset(cx, top), 3.4f, StrokeCap.Round)
            drawLine(color, Offset(cx + head, top + head), Offset(cx, top), 3.4f, StrokeCap.Round)
        }
    }
}

@Composable
private fun ShieldIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.50f, h * 0.06f)
            lineTo(w * 0.84f, h * 0.18f)
            lineTo(w * 0.84f, h * 0.48f)
            cubicTo(w * 0.84f, h * 0.74f, w * 0.68f, h * 0.88f, w * 0.50f, h * 0.96f)
            cubicTo(w * 0.32f, h * 0.88f, w * 0.16f, h * 0.74f, w * 0.16f, h * 0.48f)
            lineTo(w * 0.16f, h * 0.18f)
            close()
        }
        drawPath(path, color, style = Stroke(width = w * 0.075f, cap = StrokeCap.Round))
        val check = Path().apply {
            moveTo(w * 0.34f, h * 0.50f)
            lineTo(w * 0.46f, h * 0.62f)
            lineTo(w * 0.68f, h * 0.36f)
        }
        drawPath(check, color, style = Stroke(width = w * 0.075f, cap = StrokeCap.Round))
    }
}

@Composable
private fun BoltIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.56f, h * 0.04f)
            lineTo(w * 0.24f, h * 0.54f)
            lineTo(w * 0.46f, h * 0.54f)
            lineTo(w * 0.38f, h * 0.96f)
            lineTo(w * 0.78f, h * 0.42f)
            lineTo(w * 0.54f, h * 0.42f)
            close()
        }
        drawPath(path, color)
    }
}

@Composable
private fun WifiIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height * 0.78f)
        for (fraction in listOf(0.34f, 0.58f, 0.82f)) {
            val r = size.minDimension * fraction
            drawArc(
                color = color,
                startAngle = 205f,
                sweepAngle = 130f,
                useCenter = false,
                topLeft = Offset(center.x - r, center.y - r),
                size = Size(r * 2, r * 2),
                style = Stroke(width = size.minDimension * 0.075f, cap = StrokeCap.Round),
            )
        }
        drawCircle(color, radius = size.minDimension * 0.07f, center = center)
    }
}

@Composable
private fun BottomDots(modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
    ) {
        // Deterministic dotted wave along the bottom, as in the reference.
        var i = 0
        while (i < 150) {
            val x = (i * 37 % 1000) / 1000f * size.width
            val wave = sin((x / size.width) * 9.0).toFloat()
            val y = size.height * (0.55f + 0.30f * wave) +
                ((i * 53 % 17) - 8) * 1.4f
            val r = 1.2f + (i % 4) * 0.75f
            drawCircle(
                color = GlowBlue.copy(alpha = 0.24f + (i % 5) * 0.11f),
                radius = r,
                center = Offset(x, y.coerceIn(2f, size.height - 2f)),
            )
            i++
        }
        // A few brighter sparkles.
        var j = 0
        while (j < 26) {
            val x = (j * 83 % 1000) / 1000f * size.width
            val y = size.height * (0.35f + (j % 5) * 0.11f)
            drawCircle(BrightBlue.copy(alpha = 0.75f), radius = 1.8f, center = Offset(x, y))
            j++
        }
    }
}

// Builds a short, credential-free detail string from the core's raw
// state callback (e.g. "AUTH", "RECONNECTING: tls-error") so a failed
// connection can be diagnosed from what the UI shows.
private fun coreDetailOf(state: String?, logmessage: String?): String? {
    val cleanState = state?.trim()?.takeIf { it.isNotEmpty() }
    val cleanMessage = logmessage?.trim()?.trim(',')?.trim()
        ?.takeIf { it.isNotEmpty() }
    val combined = when {
        cleanState != null && cleanMessage != null -> cleanState + ": " + cleanMessage
        cleanState != null -> cleanState
        else -> cleanMessage
    }
    return combined?.take(160)
}

// ----------------------------------------------------------------------
// Formatting helpers
// ----------------------------------------------------------------------

private fun formatBytesParts(bytes: Long): Pair<String, String> = when {
    bytes < 1024 -> bytes.toString() to "B"
    bytes < 1024 * 1024 ->
        String.format(Locale.US, "%.1f", bytes / 1024.0) to "KB"
    bytes < 1024L * 1024 * 1024 ->
        String.format(Locale.US, "%.1f", bytes / (1024.0 * 1024.0)) to "MB"
    else ->
        String.format(Locale.US, "%.2f", bytes / (1024.0 * 1024.0 * 1024.0)) to "GB"
}

private fun formatRate(bytesPerSecond: Long): String {
    val (number, unit) = formatBytesParts(bytesPerSecond)
    return "$number $unit/s"
}

private fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}
