package com.slwogames.tv

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.slwogames.tv.overlay.TvOverlayService
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TvOverlayService.start(this)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF00E5FF), background = Color(0xFF070B14), surface = Color(0xFF0F1626))) {
                    val state by TvOverlayService.state.collectAsState()
                    val qrBmp = remember(state.ip, state.token) {
                        val qrJson = JSONObject().put("host", state.ip).put("port", state.port).put("token", state.token).toString()
                        makeQr(qrJson)
                    }

                    Column(
                        modifier = Modifier.fillMaxSize()
                            .background(Brush.linearGradient(listOf(Color(0xFF030914), Color(0xFF0B1930))))
                            .padding(horizontal = 28.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(62.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("🎮  SLWO GAMES 2.0", fontSize = 27.sp, fontWeight = FontWeight.Black, color = Color(0xFF08BDF5))
                            Spacer(Modifier.weight(1f))
                            Text("TCL  •  Google TV", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(0xFFEAF5FF))
                            Spacer(Modifier.width(22.dp))
                            Text(
                                if (state.connectedPhone != null) "● الهاتف متصل" else "● بانتظار الهاتف",
                                fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                color = if (state.connectedPhone != null) Color(0xFF4ADE80) else Color(0xFFFBBF24)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(24.dp)
                        ) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF0F1626)),
                            border = BorderStroke(1.dp, Color(0xFF1E293B)),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.weight(0.36f)
                        ) {
                            Column(modifier = Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("SLWO GAMES", fontSize = 30.sp, fontWeight = FontWeight.Black, color = Color(0xFF08BDF5))
                                Text("TV EXPERIENCE  •  2.0", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF00E0F2))
                                Text("مركز الربط والترجمة الذكية للألعاب", fontSize = 13.sp, color = Color(0xFF9CB2C9))
                                Box(modifier = Modifier.size(180.dp).background(Color.White, RoundedCornerShape(16.dp)).padding(8.dp)) {
                                    if (qrBmp != null) Image(qrBmp.asImageBitmap(), "QR", Modifier.fillMaxSize())
                                }
                                Text("IP: ${state.ip}", fontFamily = FontFamily.Monospace, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8))
                                Text("رمز الربط: ${state.token}", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFACC15))
                                Text(
                                    text = if (state.connectedPhone != null) "● متصل بـ ${state.connectedPhone}" else "○ بانتظار اتصال الهاتف",
                                    color = if (state.connectedPhone != null) Color(0xFF4ADE80) else Color(0xFFFBBF24),
                                    fontWeight = FontWeight.Bold
                                )
                                Text("DESIGNED BY TAHIR ALSALAMA", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF64748B))
                            }
                        }

                        Column(modifier = Modifier.weight(0.64f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = if (state.overlayGranted) Color(0xFF0B2520) else Color(0xFF2D1622)),
                                border = BorderStroke(1.dp, if (state.overlayGranted) Color(0xFF059669) else Color(0xFF9F1239)),
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = if (state.overlayGranted) "العرض التكيفي فوق HDMI: جاهز ومفعّل ✓" else "العرض فوق HDMI: يحتاج تفعيل الصلاحية",
                                        fontSize = 17.sp, fontWeight = FontWeight.Bold,
                                        color = if (state.overlayGranted) Color(0xFF4ADE80) else Color(0xFFFCA5A5)
                                    )
                                    if (!state.overlayGranted) {
                                        Text("adb shell appops set com.slwogames.tv SYSTEM_ALERT_WINDOW allow", fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = Color(0xFFFDE047))
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(onClick = { openPerms() }) { Text("فتح إعدادات الصلاحية") }
                                        OutlinedButton(onClick = { TvOverlayService.send(this@MainActivity, TvOverlayService.ACTION_REFRESH) }) { Text("تحديث") }
                                        OutlinedButton(onClick = { TvOverlayService.send(this@MainActivity, TvOverlayService.ACTION_TEST) }) { Text("تجربة ألوان القوائم") }
                                    }
                                }
                            }

                            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF0F1626)), border = BorderStroke(1.dp, Color(0xFF1E293B)), shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("التحكم بالترجمة التكيفية", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(0xFF00E5FF))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { TvOverlayService.send(this@MainActivity, TvOverlayService.ACTION_TOGGLE_VIS) }) {
                                            Text(if (state.visible) "الترجمة: ظاهرة" else "الترجمة: مخفية")
                                        }
                                        OutlinedButton(onClick = { TvOverlayService.send(this@MainActivity, TvOverlayService.ACTION_FONT_DOWN) }) { Text("تصغير الخط (-)") }
                                        OutlinedButton(onClick = { TvOverlayService.send(this@MainActivity, TvOverlayService.ACTION_FONT_UP) }) { Text("تكبير الخط (+)") }
                                    }
                                    if (state.lastText.isNotBlank()) {
                                        Text("آخر نص مترجم: ${state.lastText}", color = Color.White, fontSize = 15.sp)
                                    }
                                }
                            }
                        }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() { super.onResume(); TvOverlayService.send(this, TvOverlayService.ACTION_REFRESH) }

    private fun openPerms() {
        val i = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
        if (i.resolveActivity(packageManager) != null) startActivity(i) else startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun makeQr(content: String): Bitmap? = runCatching {
        val m = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 300, 300)
        Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).apply {
            for (x in 0 until 300) for (y in 0 until 300) setPixel(x, y, if (m[x, y]) AndroidColor.parseColor("#070B14") else AndroidColor.WHITE)
        }
    }.getOrNull()
}
