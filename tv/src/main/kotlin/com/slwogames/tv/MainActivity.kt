package com.slwogames.tv

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalLayoutDirection
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.slwogames.tv.overlay.TvOverlayService
import org.json.JSONObject

private val SlwoBg = Color(0xFF030914)
private val SlwoPanel = Color(0xFF101D30)
private val SlwoCyan = Color(0xFF08BDF5)
private val SlwoMuted = Color(0xFF9CB2C9)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TvOverlayService.start(this)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(colorScheme = darkColorScheme(primary = SlwoCyan, background = SlwoBg, surface = SlwoPanel)) {
                    val state by TvOverlayService.state.collectAsState()
                    var selectedPage by remember { mutableIntStateOf(0) }
                    val qrBmp = remember(state.ip, state.token) {
                        makeQr(JSONObject().put("host", state.ip).put("port", state.port).put("token", state.token).toString())
                    }

                    Row(
                        modifier = Modifier.fillMaxSize()
                            .background(Brush.linearGradient(listOf(Color(0xFF030914), Color(0xFF0B1930))))
                    ) {
                        Column(
                            modifier = Modifier.width(218.dp).fillMaxHeight()
                                .background(Color(0xFF071426))
                                .padding(horizontal = 16.dp, vertical = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("SLWO", fontSize = 31.sp, fontWeight = FontWeight.Black, color = SlwoCyan)
                            Text("GAMES  •  TV 2.0", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFB7D5EC))
                            Spacer(Modifier.height(14.dp))
                            NavEntry("⌂   الرئيسية", selectedPage == 0) { selectedPage = 0 }
                            NavEntry("▣   ربط الهاتف", selectedPage == 1) { selectedPage = 1 }
                            NavEntry("字幕   الترجمة", selectedPage == 2) { selectedPage = 2 }
                            NavEntry("⚙   الإعدادات", selectedPage == 3) { selectedPage = 3 }
                            Spacer(Modifier.weight(1f))
                            Text("SLWO REMOTE PLAY", fontSize = 10.sp, color = Color(0xFF66829E), fontWeight = FontWeight.Bold)
                            Text("DESIGNED BY\nTAHIR ALSALAMA", fontSize = 10.sp, color = Color(0xFF66829E), lineHeight = 15.sp)
                        }

                        Column(
                            modifier = Modifier.fillMaxSize().weight(1f)
                                .padding(horizontal = 26.dp, vertical = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().height(58.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        when (selectedPage) {
                                            1 -> "ربط الهاتف"
                                            2 -> "الترجمة التكيفية"
                                            3 -> "إعدادات التلفزيون"
                                            else -> "مركز التحكم"
                                        },
                                        fontSize = 25.sp, fontWeight = FontWeight.Black, color = Color.White
                                    )
                                    Text("الترجمة العربية لألعاب PlayStation", fontSize = 12.sp, color = SlwoMuted)
                                }
                                Spacer(Modifier.weight(1f))
                                StatusPill(
                                    if (state.connectedPhone != null) "الهاتف متصل" else "بانتظار الهاتف",
                                    if (state.connectedPhone != null) Color(0xFF4ADE80) else Color(0xFFFBBF24)
                                )
                                Spacer(Modifier.width(12.dp))
                                StatusPill(
                                    if (state.overlayGranted) "Overlay جاهز" else "الصلاحية مطلوبة",
                                    if (state.overlayGranted) Color(0xFF4ADE80) else Color(0xFFFCA5A5)
                                )
                            }

                            when (selectedPage) {
                                1 -> PairingPage(qrBmp, state.ip, state.port, state.token, state.connectedPhone)
                                2 -> TranslationPage(
                                    state.lastText,
                                    state.visible,
                                    state.fontScale,
                                    onToggle = { TvOverlayService.send(this@MainActivity, TvOverlayService.ACTION_TOGGLE_VIS) },
                                    onSmall = { TvOverlayService.send(this@MainActivity, TvOverlayService.ACTION_FONT_DOWN) },
                                    onLarge = { TvOverlayService.send(this@MainActivity, TvOverlayService.ACTION_FONT_UP) },
                                    onTest = { TvOverlayService.send(this@MainActivity, TvOverlayService.ACTION_TEST) }
                                )
                                3 -> SettingsPage(
                                    state.overlayGranted,
                                    onPermission = { openPerms() },
                                    onRefresh = { TvOverlayService.send(this@MainActivity, TvOverlayService.ACTION_REFRESH) }
                                )
                                else -> HomePage(
                                    qrBmp, state.ip, state.port, state.token, state.connectedPhone,
                                    state.overlayGranted, state.lastText, state.visible, state.fontScale, state.selectedGame,
                                    onPair = { selectedPage = 1 },
                                    onToggle = { TvOverlayService.send(this@MainActivity, TvOverlayService.ACTION_TOGGLE_VIS) },
                                    onSmall = { TvOverlayService.send(this@MainActivity, TvOverlayService.ACTION_FONT_DOWN) },
                                    onLarge = { TvOverlayService.send(this@MainActivity, TvOverlayService.ACTION_FONT_UP) },
                                    onTest = { TvOverlayService.send(this@MainActivity, TvOverlayService.ACTION_TEST) },
                                    onPermission = { openPerms() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        TvOverlayService.send(this, TvOverlayService.ACTION_REFRESH)
    }

    private fun openPerms() {
        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + packageName))
        if (intent.resolveActivity(packageManager) != null) startActivity(intent)
        else startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun makeQr(content: String): Bitmap? = runCatching {
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 320, 320)
        Bitmap.createBitmap(320, 320, Bitmap.Config.ARGB_8888).apply {
            for (x in 0 until 320) for (y in 0 until 320) {
                setPixel(x, y, if (matrix[x, y]) AndroidColor.parseColor("#071426") else AndroidColor.WHITE)
            }
        }
    }.getOrNull()
}

@Composable
private fun NavEntry(title: String, selected: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(52.dp).focusable(),
        shape = RoundedCornerShape(13.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) Color(0xFF0D4970) else Color(0xFF0C1B2D),
            contentColor = if (selected) Color.White else SlwoMuted
        ),
        border = if (selected) BorderStroke(1.dp, SlwoCyan) else null
    ) {
        Text(title, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
private fun StatusPill(label: String, color: Color) {
    Surface(color = color.copy(alpha = 0.12f), shape = RoundedCornerShape(50), border = BorderStroke(1.dp, color.copy(alpha = 0.55f))) {
        Text(label, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
    }
}

@Composable
private fun Panel(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = SlwoPanel),
        border = BorderStroke(1.dp, Color(0xFF23415D)),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(11.dp), content = content)
    }
}

@Composable
private fun PairingPage(qr: Bitmap?, ip: String, port: Int, token: String, phone: String?) {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Panel("امسح رمز الربط", Modifier.weight(0.48f)) {
            Text("افتح SLWO GAMES على الهاتف وامسح هذا الرمز أو أدخل البيانات يدوياً", color = SlwoMuted, fontSize = 13.sp)
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(Modifier.size(240.dp).background(Color.White, RoundedCornerShape(18.dp)).padding(10.dp)) {
                    if (qr != null) Image(qr.asImageBitmap(), "QR pairing", Modifier.fillMaxSize())
                }
            }
        }
        Panel("بيانات الاتصال", Modifier.weight(0.52f)) {
            Text("عنوان التلفزيون", color = SlwoMuted, fontSize = 13.sp)
            Text(ip + ":" + port, fontFamily = FontFamily.Monospace, fontSize = 25.sp, fontWeight = FontWeight.Bold, color = SlwoCyan)
            Divider(color = Color(0xFF23415D))
            Text("رمز الربط", color = SlwoMuted, fontSize = 13.sp)
            Text(token, fontSize = 34.sp, fontWeight = FontWeight.Black, color = Color(0xFFFACC15))
            Divider(color = Color(0xFF23415D))
            Text(if (phone != null) "متصل بـ " + phone else "لا يوجد هاتف متصل حالياً", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = if (phone != null) Color(0xFF4ADE80) else Color(0xFFFBBF24))
            Text("تأكد أن الهاتف والتلفزيون على شبكة Wi-Fi نفسها.", fontSize = 12.sp, color = SlwoMuted)
        }
    }
}

@Composable
private fun HomePage(
    qr: Bitmap?, ip: String, port: Int, token: String, phone: String?, overlayReady: Boolean,
    lastText: String, visible: Boolean, fontScale: Float, selectedGame: String,
    onPair: () -> Unit, onToggle: () -> Unit, onSmall: () -> Unit, onLarge: () -> Unit,
    onTest: () -> Unit, onPermission: () -> Unit
) {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(Modifier.weight(0.42f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Panel("حالة النظام", Modifier.fillMaxWidth().weight(0.34f)) {
                StatusLine("اتصال الهاتف", if (phone != null) "متصل" else "بانتظار الاتصال", if (phone != null) Color(0xFF4ADE80) else Color(0xFFFBBF24))
                StatusLine("العرض فوق اللعبة", if (overlayReady) "مفعّل" else "غير مفعّل", if (overlayReady) Color(0xFF4ADE80) else Color(0xFFFCA5A5))
                StatusLine("اللعبة المحددة", selectedGame, SlwoCyan)
                StatusLine("خدمة الترجمة", if (visible) "جاهزة للعرض" else "مخفية", SlwoCyan)
            }
            Panel("الربط السريع", Modifier.fillMaxWidth().weight(0.66f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (qr != null) Image(qr.asImageBitmap(), "Pair QR", Modifier.size(110.dp).background(Color.White, RoundedCornerShape(10.dp)).padding(5.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(ip + ":" + port, color = SlwoCyan, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("رمز: " + token, color = Color(0xFFFACC15), fontSize = 18.sp, fontWeight = FontWeight.Black)
                    }
                }
                Button(onClick = onPair, modifier = Modifier.fillMaxWidth().height(46.dp)) { Text("تفاصيل الربط") }
            }
        }
        Column(Modifier.weight(0.58f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Panel("معاينة الترجمة", Modifier.fillMaxWidth().weight(0.60f)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("SLWO LIVE SUBTITLES", color = SlwoCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    StatusPill(if (visible) "الترجمة ظاهرة" else "الترجمة مخفية", if (visible) Color(0xFF4ADE80) else Color(0xFFFBBF24))
                }
                Box(
                    Modifier.fillMaxWidth().weight(1f).background(
                        Brush.linearGradient(listOf(Color(0xFF142A43), Color(0xFF071426))),
                        RoundedCornerShape(15.dp)
                    ).padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (lastText.isBlank()) "سيظهر هنا آخر نص عربي يصل من الهاتف" else lastText,
                        color = Color.White, fontSize = (19f * fontScale).sp,
                        fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
            Panel("التحكم السريع", Modifier.fillMaxWidth().weight(0.40f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Button(onClick = onToggle, modifier = Modifier.weight(1f)) { Text(if (visible) "إخفاء الترجمة" else "إظهار الترجمة") }
                    OutlinedButton(onClick = onSmall) { Text("A−") }
                    OutlinedButton(onClick = onLarge) { Text("A+") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    OutlinedButton(onClick = onTest) { Text("اختبار مواضع الترجمة") }
                    if (!overlayReady) Button(onClick = onPermission) { Text("تفعيل صلاحية العرض") }
                }
            }
        }
    }
}

@Composable
private fun TranslationPage(lastText: String, visible: Boolean, fontScale: Float, onToggle: () -> Unit, onSmall: () -> Unit, onLarge: () -> Unit, onTest: () -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Panel("معاينة مباشرة للترجمة", Modifier.fillMaxWidth().weight(1f)) {
            Text("النص الأخير المرسل من الهاتف", fontSize = 13.sp, color = SlwoMuted)
            Box(Modifier.fillMaxWidth().weight(1f).background(Color(0xFF071426), RoundedCornerShape(16.dp)).padding(22.dp), contentAlignment = Alignment.Center) {
                Text(if (lastText.isBlank()) "بانتظار وصول نص مترجم من الهاتف..." else lastText, color = Color.White, fontSize = (25f * fontScale).sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onToggle) { Text(if (visible) "إخفاء الترجمة" else "إظهار الترجمة") }
                OutlinedButton(onClick = onSmall) { Text("تصغير النص") }
                OutlinedButton(onClick = onLarge) { Text("تكبير النص") }
                OutlinedButton(onClick = onTest) { Text("اختبار المواقع") }
            }
        }
    }
}

@Composable
private fun SettingsPage(overlayReady: Boolean, onPermission: () -> Unit, onRefresh: () -> Unit) {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Panel("صلاحية العرض فوق HDMI", Modifier.weight(1f)) {
            Text(if (overlayReady) "صلاحية العرض مفعّلة على التلفزيون." else "يحتاج التطبيق إلى صلاحية الظهور فوق التطبيقات لعرض الترجمة فوق الصورة.", color = if (overlayReady) Color(0xFF4ADE80) else Color(0xFFFCA5A5), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Button(onClick = onPermission) { Text("فتح إعدادات الصلاحية") }
            OutlinedButton(onClick = onRefresh) { Text("إعادة فحص الصلاحية") }
        }
        Panel("طريقة الاستخدام", Modifier.weight(1f)) {
            Text("١. افتح تطبيق SLWO GAMES على الهاتف.", color = Color.White, fontSize = 15.sp)
            Text("٢. اربط الهاتف باستخدام IP ورمز الربط.", color = Color.White, fontSize = 15.sp)
            Text("٣. ابدأ جلسة Remote Play من الهاتف.", color = Color.White, fontSize = 15.sp)
            Text("٤. تظهر الترجمة فوق الصورة ويُحدّث موضعها حسب النص الملتقط.", color = Color.White, fontSize = 15.sp)
        }
    }
}

@Composable
private fun StatusLine(title: String, value: String, color: Color) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = SlwoMuted, fontSize = 13.sp)
        Spacer(Modifier.weight(1f))
        Text(value, color = color, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}
