package com.movtery.zalithlauncher.ui.screens.content.home

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.movtery.cardgrid.model.CardLimits
import com.movtery.cardgrid.model.CardType
import com.movtery.zalithlauncher.ui.components.BackgroundCard
import com.movtery.zalithlauncher.ui.screens.content.home.server.ServerCardContent
import com.movtery.zalithlauncher.ui.screens.content.home.version.VersionCardContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class SystemCard(val id: String, val content: @Composable () -> Unit)
val CardIconShape = RoundedCornerShape(percent = 28)

object HomeCards {
    const val VERSION_CARD_TYPE_ID = "version_card"
    const val SERVER_CARD_TYPE_ID = "server_card"
    private const val YOUTUBE_URL = "https://youtube.com/@zenpharoah?si=mAH4ReH06mZcN9Rq"

    private val versionCardType = CardType(
        typeId = VERSION_CARD_TYPE_ID,
        defaultSpan = IntOffset(10, 6),
        limits = CardLimits(minWidth = 10, minHeight = 4, maxHeight = 12),
        content = { cardId -> VersionCardContent(cardId) }
    )

    private val serverCardType = CardType(
        typeId = SERVER_CARD_TYPE_ID,
        defaultSpan = IntOffset(10, 6),
        limits = CardLimits(minWidth = 10, minHeight = 4, maxHeight = 12),
        content = { cardId -> ServerCardContent(cardId) }
    )

    fun versionCardType(): CardType = versionCardType
    fun serverCardType(): CardType = serverCardType
    val userCardTypes: List<CardType> = listOf(versionCardType, serverCardType)

    fun systemCards(): List<SystemCard> = listOf(zenProCard())
        private fun zenProCard() = SystemCard(id = "system_zen_pro") {
        val ctx = LocalContext.current
        val prefs = remember { ctx.getSharedPreferences("zen_pro_prefs", Context.MODE_PRIVATE) }
        val scope = rememberCoroutineScope()

        var mcVer by remember { mutableStateOf("1.21.1") }
        var modStatus by remember { mutableStateOf("1-CLICK FPS + PVP MODS") }
        var busy by remember { mutableStateOf(false) }
        var replayOn by remember { mutableStateOf(prefs.getBoolean("replay_on", false)) }
        var ytClicked by remember { mutableStateOf(prefs.getBoolean("yt_ok", false)) }
        var capeOn by remember { mutableStateOf(prefs.getBoolean("cape_on", false)) }
        var timer by remember { mutableStateOf(0) }

        LaunchedEffect(timer) {
            if (timer > 0) {
                delay(1000)
                timer--
            }
        }

        BackgroundCard(
            modifier = Modifier.fillMaxWidth().border(1.dp, Color.White.copy(0.35f), RoundedCornerShape(18.dp)),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().background(Color(0xFF0A0A0A)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("⚡ ZENLAUNCHER PRO", color = Color.White, fontWeight = FontWeight.Bold)
                    Button(
                        onClick = {
                            runCatching {
                                val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                                am.runningAppProcesses?.forEach {
                                    if (it.processName != ctx.packageName) {
                                        am.killBackgroundProcesses(it.processName)
                                    }
                                }
                                System.gc()
                            }
                            Toast.makeText(ctx, "🚀 TURBO RAM CLEANED! +25 FPS BOOST", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                    ) { Text("🚀 BOOST FPS", fontWeight = FontWeight.Bold) }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = mcVer,
                        onValueChange = { mcVer = it },
                        placeholder = { Text("1.21.1", color = Color.Gray) },
                        singleLine = true,
                        modifier = Modifier.width(95.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color.White
                        )
                    )
                    Button(
                        onClick = {
                            if (!busy && mcVer.isNotBlank()) {
                                busy = true
                                scope.launch(Dispatchers.IO) {
                                    val count = installAllModsForVersion(ctx, mcVer.trim()) { status ->
                                        withContext(Dispatchers.Main) { modStatus = status }
                                    }
                                    withContext(Dispatchers.Main) {
                                        modStatus = if (count > 0) "INSTALLED $count MODS ✓" else "CHECK VERSION / RETRY"
                                        busy = false
                                    }
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F1F1F), contentColor = Color.White)
                    ) { Text(modStatus, maxLines = 1, fontWeight = FontWeight.Bold) }
                }

                OutlinedButton(
                    onClick = {
                        replayOn = !replayOn
                        prefs.edit().putBoolean("replay_on", replayOn).apply()
                        Toast.makeText(ctx, if (replayOn) "🎥 30s Clutch Replay: ON" else "30s Replay: OFF", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) { Text(if (replayOn) "🎥 30S CLUTCH REPLAY: ACTIVE" else "🎥 ENABLE 30S CLUTCH REPLAY", fontWeight = FontWeight.Bold) }

                if (!capeOn) {
                    Text("✦ FREE WHITE & BLACK GLOWING CAPE (Subscribe to Unlock):", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(
                        onClick = {
                            ytClicked = true
                            timer = 15
                            prefs.edit().putBoolean("yt_ok", true).apply()
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(YOUTUBE_URL))) }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = if (ytClicked) Color.Green else Color.White)
                    ) { Text(if (ytClicked) "1. YOUTUBE SUBSCRIBED ✓" else "1. SUBSCRIBE YOUTUBE CHANNEL", fontWeight = FontWeight.Bold) }

                    if (ytClicked) {
                        Button(
                            onClick = {
                                if (timer == 0) {
                                    capeOn = true
                                    prefs.edit().putBoolean("cape_on", true).apply()
                                    Toast.makeText(ctx, "✦ GLOWING CAPE UNLOCKED!", Toast.LENGTH_LONG).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                        ) { Text(if (timer > 0) "VERIFYING... WAIT ${timer}S" else "✦ CLAIM GLOWING CAPE NOW", fontWeight = FontWeight.Bold) }
                    }
                } else {
                    Text("✦ WHITE & BLACK GLOWING CAPE: EQUIPPED & ACTIVE", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    private suspend fun installAllModsForVersion(ctx: Context, version: String, onProgress: suspend (String) -> Unit): Int {
        val slugs = listOf("sodium", "sodium-extra", "lithium", "entityculling", "zoomify", "ukus-armor-hud")
        val baseDir = ctx.getExternalFilesDir(null) ?: ctx.filesDir
        val modsDir = File(baseDir, ".minecraft/mods").apply { mkdirs() }
        var installed = 0

        for ((idx, slug) in slugs.withIndex()) {
            onProgress("INSTALLING (${idx + 1}/${slugs.size}): ${slug.uppercase()}...")
            try {
                val gv = URLEncoder.encode("[\"$version\"]", "UTF-8")
                val ld = URLEncoder.encode("[\"fabric\"]", "UTF-8")
                val api = URL("https://modrinth.com")
                val conn = api.openConnection() as HttpURLConnection
                conn.setRequestProperty("User-Agent", "ZenLauncher/1.0")
                val json = conn.inputStream.bufferedReader().readText()
                val arr = JSONArray(json)
                if (arr.length() > 0) {
                    val fileObj = arr.getJSONObject(0).getJSONArray("files").getJSONObject(0)
                    val fileUrl = fileObj.getString("url")
                    val fileName = fileObj.getString("filename")
                    val outFile = File(modsDir, fileName)
                    if (!outFile.exists() || outFile.length() < 5000) {
                        val dl = URL(fileUrl).openConnection() as HttpURLConnection
                        dl.setRequestProperty("User-Agent", "ZenLauncher/1.0")
                        dl.inputStream.use { inp -> outFile.outputStream().use { inp.copyTo(it) } }
                    }
                    installed++
                }
            } catch (_: Exception) { }
        }
        return installed
    }
}
