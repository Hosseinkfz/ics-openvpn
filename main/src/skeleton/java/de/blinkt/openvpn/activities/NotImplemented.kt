/*
 * KFZ VPN — main (and only) screen of the skeleton build.
 *
 * Written from scratch for KFZ VPN on top of the ics-openvpn core
 * (GPLv2, same license as the core). UI design inspired by common
 * Persian VPN apps; no third-party UI code is copied.
 *
 * The class keeps the name/package of the skeleton stub it replaces
 * (de.blinkt.openvpn.activities.NotImplemented) because the skeleton
 * AndroidManifest and the LogWindow stub reference it.
 */

package de.blinkt.openvpn.activities

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.VpnService
import android.os.Bundle
import android.os.IBinder
import android.os.RemoteException
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlinx.coroutines.delay

data class KfzServer(val asset: String, val displayName: String, val flag: String, val source: String)

val KFZ_SERVERS: List<KfzServer> = listOf(
    KfzServer("albania.ovpn", "آلبانی", "🇦🇱", "Pro_nic"),
    KfzServer("iran.ovpn", "ایران", "🇮🇷", "Pro_nic"),
    KfzServer("peru.ovpn", "پرو", "🇵🇪", "Pro_nic"),
    KfzServer("denmark.ovpn", "دانمارک", "🇩🇰", "Pro_nic"),
    KfzServer("india.ovpn", "هند", "🇮🇳", "Pro_nic"),
    KfzServer("italy.ovpn", "ایتالیا", "🇮🇹", "Pro_nic"),
    KfzServer("morocco.ovpn", "مراکش", "🇲🇦", "Pro_nic"),
    KfzServer("ukraine.ovpn", "اوکراین", "🇺🇦", "Pro_nic"),
    KfzServer("cloudaxis.ovpn", "سرور شخصی (CloudAxis)", "🖥️", "شخصی"),
)

open class NotImplemented : ComponentActivity() {

    private val levelState = mutableStateOf(ConnectionStatus.LEVEL_NOTCONNECTED)
    private val connectedUuidState = mutableStateOf<String?>(null)
    private val bytesInState = mutableLongStateOf(0L)
    private val bytesOutState = mutableLongStateOf(0L)
    private val profilesState = mutableStateOf<List<VpnProfile>>(emptyList())
    private val selectedUuidState = mutableStateOf<String?>(null)
    private val connectedSinceState = mutableLongStateOf(0L)

    private var pendingProfile: VpnProfile? = null

    private val prefs by lazy { getSharedPreferences("kfz_vpn", Context.MODE_PRIVATE) }

    private val vpnPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val profile = pendingProfile
            pendingProfile = null
            if (result.resultCode == Activity.RESULT_OK && profile != null) {
                VPNLaunchHelper.startOpenVpn(profile, baseContext, "KFZ VPN", true)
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
            levelState.value = lvl
            when (lvl) {
                ConnectionStatus.LEVEL_CONNECTED -> {
                    if (connectedSinceState.longValue == 0L) {
                        val now = System.currentTimeMillis()
                        connectedSinceState.longValue = now
                        prefs.edit().putLong("connected_since", now).apply()
                    }
                }
                ConnectionStatus.LEVEL_NOTCONNECTED -> {
                    connectedSinceState.longValue = 0L
                    prefs.edit().remove("connected_since").apply()
                }
                else -> Unit
            }
        }

        override fun setConnectedVPN(uuid: String?) {
            connectedUuidState.value = uuid
        }
    }

    private val byteCountListener = object : VpnStatus.ByteCountListener {
        override fun updateByteCount(inBytes: Long, outBytes: Long, diffIn: Long, diffOut: Long) {
            bytesInState.longValue = inBytes
            bytesOutState.longValue = outBytes
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        selectedUuidState.value = prefs.getString("selected_uuid", null)
        connectedSinceState.longValue = prefs.getLong("connected_since", 0L)

        importProfilesIfNeeded()

        setContent {
            MaterialTheme(colorScheme = kfzDarkColors()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        KfzHomeScreen(
                            level = levelState.value,
                            profiles = profilesState.value,
                            selectedUuid = selectedUuidState.value,
                            connectedUuid = connectedUuidState.value,
                            bytesIn = bytesInState.longValue,
                            bytesOut = bytesOutState.longValue,
                            connectedSince = connectedSinceState.longValue,
                            onConnectButton = { onConnectButton() },
                            onServerTap = { profile -> connectTo(profile) },
                        )
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        VpnStatus.addStateListener(stateListener)
        VpnStatus.addByteCountListener(byteCountListener)
        refreshProfiles()
    }

    override fun onStop() {
        VpnStatus.removeStateListener(stateListener)
        VpnStatus.removeByteCountListener(byteCountListener)
        super.onStop()
    }

    // ------------------------------------------------------------------
    // Profile import (first run, idempotent)
    // ------------------------------------------------------------------

    private fun importProfilesIfNeeded() {
        Thread {
            try {
                val pm = ProfileManager.getInstance(this)
                var changed = false
                for (server in KFZ_SERVERS) {
                    if (pm.getProfileByName(server.displayName) == null) {
                        try {
                            val parser = ConfigParser()
                            assets.open("kfz_profiles/" + server.asset).use { input ->
                                parser.parseConfig(InputStreamReader(input, Charsets.UTF_8))
                            }
                            val profile = parser.convertProfile()
                            profile.mName = server.displayName
                            pm.addProfile(profile)
                            changed = true
                        } catch (e: Exception) {
                            VpnStatus.logException("KFZ import failed: " + server.asset, e)
                        }
                    }
                }
                if (changed) {
                    pm.saveProfileList(this)
                }
            } catch (e: Exception) {
                VpnStatus.logException("KFZ import failed", e)
            }
            refreshProfiles()
        }.start()
    }

    private fun refreshProfiles() {
        val pm = ProfileManager.getInstance(this)
        val list = KFZ_SERVERS.mapNotNull { server -> pm.getProfileByName(server.displayName) }
        runOnUiThread { profilesState.value = list }
    }

    // ------------------------------------------------------------------
    // Connect / disconnect — mirrors the core's own LaunchVPN /
    // DisconnectVPN activities.
    // ------------------------------------------------------------------

    private fun onConnectButton() {
        val level = levelState.value
        if (level == ConnectionStatus.LEVEL_CONNECTED ||
            level == ConnectionStatus.LEVEL_CONNECTING_SERVER_REPLIED ||
            level == ConnectionStatus.LEVEL_CONNECTING_NO_SERVER_REPLY_YET ||
            level == ConnectionStatus.LEVEL_START
        ) {
            disconnect()
        } else {
            val profile = currentSelectedProfile() ?: profilesState.value.firstOrNull()
            if (profile != null) {
                connectTo(profile)
            }
        }
    }

    private fun currentSelectedProfile(): VpnProfile? {
        val profiles = profilesState.value
        val connected = profiles.firstOrNull { it.uuidString == connectedUuidState.value }
        if (connected != null) return connected
        return profiles.firstOrNull { it.uuidString == selectedUuidState.value }
    }

    private fun connectTo(profile: VpnProfile) {
        selectedUuidState.value = profile.uuidString
        prefs.edit().putString("selected_uuid", profile.uuidString).apply()

        // Same permission flow as the core's LaunchVPN activity.
        val prepareIntent = VpnService.prepare(this)
        if (prepareIntent != null) {
            pendingProfile = profile
            vpnPermissionLauncher.launch(prepareIntent)
        } else {
            VPNLaunchHelper.startOpenVpn(profile, baseContext, "KFZ VPN", true)
        }
    }

    private fun disconnect() {
        // Same mechanism as the core's DisconnectVPN activity:
        // bind to OpenVPNService and call stopVPN(false) on its
        // internal binder, and mark the profile disconnected.
        ProfileManager.setConnectedVpnProfileDisconnected(this)
        val intent = Intent(this, OpenVPNService::class.java)
        intent.action = OpenVPNService.START_SERVICE
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                try {
                    IOpenVPNServiceInternal.Stub.asInterface(binder)?.stopVPN(false)
                } catch (e: RemoteException) {
                    VpnStatus.logException(e)
                }
                try {
                    unbindService(this)
                } catch (e: Exception) {
                    // already unbound
                }
            }

            override fun onServiceDisconnected(name: ComponentName?) = Unit
        }
        try {
            bindService(intent, connection, Context.BIND_AUTO_CREATE)
        } catch (e: Exception) {
            VpnStatus.logException(e)
        }
    }
}

// ----------------------------------------------------------------------
// UI (written from scratch for KFZ VPN)
// ----------------------------------------------------------------------

private fun kfzDarkColors() = darkColorScheme(
    primary = Color(0xFF4CAF7D),
    onPrimary = Color(0xFF06281A),
    background = Color(0xFF0E1512),
    onBackground = Color(0xFFE8F0EC),
    surface = Color(0xFF182420),
    onSurface = Color(0xFFE8F0EC),
    surfaceVariant = Color(0xFF22332C),
    onSurfaceVariant = Color(0xFFB9CFC5),
    error = Color(0xFFE57373),
)

@Composable
private fun KfzHomeScreen(
    level: ConnectionStatus,
    profiles: List<VpnProfile>,
    selectedUuid: String?,
    connectedUuid: String?,
    bytesIn: Long,
    bytesOut: Long,
    connectedSince: Long,
    onConnectButton: () -> Unit,
    onServerTap: (VpnProfile) -> Unit,
) {
    val connected = level == ConnectionStatus.LEVEL_CONNECTED
    val connecting = level == ConnectionStatus.LEVEL_CONNECTING_SERVER_REPLIED ||
        level == ConnectionStatus.LEVEL_CONNECTING_NO_SERVER_REPLY_YET ||
        level == ConnectionStatus.LEVEL_START
    val failed = level == ConnectionStatus.LEVEL_AUTH_FAILED

    val connectedProfile = profiles.firstOrNull { it.uuidString == connectedUuid }
    val selectedProfile = connectedProfile
        ?: profiles.firstOrNull { it.uuidString == selectedUuid }
        ?: profiles.firstOrNull()

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(connected) {
        while (connected) {
            nowMs = System.currentTimeMillis()
            delay(1000)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Spacer(Modifier.height(28.dp))
            Text(
                text = "KFZ VPN",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "سرور را انتخاب کنید؛ با یک لمس وصل شوید",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(30.dp))

            // Big connect / disconnect button
            val buttonColor = when {
                connected -> Color(0xFF2E9E63)
                failed -> Color(0xFFB03A3A)
                connecting -> Color(0xFF8A6D2F)
                else -> Color(0xFF3A4A44)
            }
            Box(
                modifier = Modifier
                    .size(190.dp)
                    .clip(CircleShape)
                    .background(buttonColor)
                    .clickable { onConnectButton() },
                contentAlignment = Alignment.Center,
            ) {
                if (connecting) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(90.dp))
                } else {
                    Text(
                        text = if (connected) "قطع اتصال" else "اتصال",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = statusText(level, connectedProfile, selectedProfile),
                fontSize = 15.sp,
                color = if (failed) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(20.dp))

            if (connected) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "متصل به: " + (connectedProfile?.name ?: "—"),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(text = "⬇ دانلود: " + formatBytes(bytesIn), fontSize = 13.sp)
                            Text(text = "⬆ آپلود: " + formatBytes(bytesOut), fontSize = 13.sp)
                        }
                        Spacer(Modifier.height(4.dp))
                        val duration = if (connectedSince > 0) nowMs - connectedSince else 0L
                        Text(
                            text = "مدت اتصال: " + formatDuration(duration),
                            fontSize = 13.sp,
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
            }

            Text(
                text = "سرورها",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
        }

        if (profiles.isEmpty()) {
            item {
                Text(
                    text = "در حال آماده‌سازی سرورها…",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(24.dp))
            }
        } else {
            items(profiles, key = { it.uuidString }) { profile ->
                val server = KFZ_SERVERS.firstOrNull { it.displayName == profile.name }
                val isActive = connected && profile.uuidString == connectedUuid
                val isSelected = profile.uuidString == selectedProfile?.uuidString
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clickable { onServerTap(profile) },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isActive || isSelected) {
                            Color(0xFF1E4634)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(text = server?.flag ?: "🌐", fontSize = 28.sp)
                        Spacer(Modifier.size(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile.name,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = server?.source ?: "",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (isActive) {
                            Text(
                                text = "● متصل",
                                color = Color(0xFF7BE0A3),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        } else if (isSelected) {
                            Text(
                                text = "انتخاب‌شده",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

private fun statusText(
    level: ConnectionStatus,
    connectedProfile: VpnProfile?,
    selectedProfile: VpnProfile?,
): String = when (level) {
    ConnectionStatus.LEVEL_CONNECTED ->
        "متصل به " + (connectedProfile?.name ?: selectedProfile?.name ?: "")
    ConnectionStatus.LEVEL_CONNECTING_SERVER_REPLIED,
    ConnectionStatus.LEVEL_CONNECTING_NO_SERVER_REPLY_YET,
    ConnectionStatus.LEVEL_START -> "در حال اتصال…"
    ConnectionStatus.LEVEL_AUTH_FAILED -> "خطا در احراز هویت سرور"
    ConnectionStatus.LEVEL_NONETWORK -> "شبکه در دسترس نیست"
    ConnectionStatus.LEVEL_VPNPAUSED -> "اتصال موقتاً متوقف است"
    ConnectionStatus.LEVEL_WAITING_FOR_USER_INPUT -> "نیازمند اقدام شما"
    else -> {
        val name = selectedProfile?.name
        if (name != null) "قطع — سرور انتخاب‌شده: $name" else "قطع"
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    bytes < 1024 * 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
}

private fun formatDuration(ms: Long): String {
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}
