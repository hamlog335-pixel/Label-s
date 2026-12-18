package com.labels.app

import android.os.Bundle
import android.content.Intent
import android.provider.Settings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter

private data class StickerSize(val label: String, val width: Int, val height: Int)
private val sizes = listOf(
    StickerSize("30 × 19", 30, 19),
    StickerSize("38 × 28", 38, 28),
    StickerSize("50 × 50", 50, 50)
)
private data class LabelData(val name: String, val purchase: String, val retail: String, val code: String)
private data class LabelStyle(
    val nameSize: Float = 11f,
    val purchaseSize: Float = 8f,
    val retailSize: Float = 13f,
    val barcodeHeight: Float = 28f,
    val showPurchase: Boolean = true,
    val codeSize: Float = 8f,
    val isFixed: Boolean = false
)

private val navy = Color(0xFF19365B)
private val page = Color(0xFFF4F6FA)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent { LabelsApp() }
    }
}

@Composable
private fun LabelsApp() {
    var selected by remember { mutableStateOf<StickerSize?>(null) }
    var label by remember { mutableStateOf<LabelData?>(null) }
    var screen by remember { mutableStateOf("home") }
    var settings by remember { mutableStateOf(false) }
    var style by remember { mutableStateOf(LabelStyle()) }
    var showPrinterDialog by remember { mutableStateOf(false) }
    var printerName by remember { mutableStateOf(LabelsPrinterManager.connectedName) }

    BackHandler(enabled = screen != "home" || settings) {
        if (settings) settings = false
        else when (screen) {
            "editor" -> screen = "form"
            "form" -> { screen = "home"; selected = null }
            else -> screen = "home"
        }
    }

    MaterialTheme(colorScheme = lightColorScheme(primary = navy, background = page, surface = Color.White)) {
        Surface(Modifier.fillMaxSize(), color = page) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)) {
                if (settings) {
                    SettingsScreen(style = style, onStyle = { style = it }, onBack = { settings = false }, onBluetooth = { showPrinterDialog = true })
                } else when (screen) {
                    "home" -> HomeScreen(onSelect = {
                        selected = it
                        if (it.width == 30 || it.width == 38) screen = "form" else screen = "sample"
                    }, onSettings = { settings = true })
                    "form" -> InputScreen(
                        size = selected!!,
                        onBack = { screen = "home"; selected = null },
                        onGenerate = { name, purchase, retail ->
                            val datePart = SimpleDateFormat("ddMMyy", Locale.US).format(Date())
                            val pricePart = retail.trim().toDoubleOrNull()?.toInt()?.coerceIn(0, 99)?.toString()?.padStart(2, '0') ?: "00"
                            val code = datePart + pricePart
                            label = LabelData(name, purchase, retail, code)
                            screen = "editor"
                        }
                    )
                    "editor" -> EditorScreen(selected!!, label!!, style, onBack = { screen = "form" }, onStyle = { style = it })
                    else -> PreviewScreen(selected!!) { screen = "home"; selected = null }
                }
            }
            if (showPrinterDialog) {
                LabelsPrinterDialog(
                    onDismiss = { showPrinterDialog = false },
                    onConnected = { printerName = it; showPrinterDialog = false }
                )
            }
        }
    }
}

@Composable
private fun TopBar(title: String, onBack: (() -> Unit)? = null, onSettings: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "واپس") }
        Text(title, Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = navy)
        if (onSettings != null) IconButton(onClick = onSettings) {
            Icon(Icons.Default.Settings, contentDescription = "سیٹنگز", tint = navy)
        }
    }
}

@Composable
private fun HomeScreen(onSelect: (StickerSize) -> Unit, onSettings: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        TopBar("Labels", onSettings = onSettings)
        Text("اسٹیکر کا سائز منتخب کریں", Modifier.align(Alignment.CenterHorizontally), fontSize = 15.sp, color = Color(0xFF68778C))
        Spacer(Modifier.height(28.dp))
        sizes.forEach { item ->
            Card(
                Modifier.fillMaxWidth().height(108.dp).clickable { onSelect(item) },
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Row(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(item.label, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = navy)
                        Text(if (item.width == 50) "اسٹیکر پریویو" else "خودکار اسٹیکر بنائیں", fontSize = 13.sp, color = Color(0xFF758398))
                    }
                    Text("›", fontSize = 32.sp, color = navy)
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun InputScreen(size: StickerSize, onBack: () -> Unit, onGenerate: (String, String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var purchase by remember { mutableStateOf("") }
    var retail by remember { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        TopBar("نیا اسٹیکر", onBack = onBack)
        Text("${size.label} mm", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = navy)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("نام") }, singleLine = true)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(purchase, { purchase = it }, Modifier.fillMaxWidth(), label = { Text("پرچیز پرائس") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(retail, { retail = it }, Modifier.fillMaxWidth(), label = { Text("ریٹیل پرائس / MRP") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = { keyboard?.hide(); onGenerate(name.trim(), purchase.trim(), retail.trim()) },
            Modifier.fillMaxWidth().height(54.dp),
            enabled = name.isNotBlank() && purchase.isNotBlank() && retail.isNotBlank(),
            shape = RoundedCornerShape(14.dp)
        ) { Text("خودکار اسٹیکر بنائیں", fontSize = 16.sp) }
    }
}

@Composable
private fun EditorScreen(size: StickerSize, data: LabelData, style: LabelStyle, onBack: () -> Unit, onStyle: (LabelStyle) -> Unit) {
    var selectedPart by remember { mutableStateOf("name") }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        TopBar("اسٹیکر ایڈیٹر", onBack = onBack)
        Text("${size.label} mm", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = Color.Gray)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            GeneratedSticker(size, data, style)
        }
        Text("جس حصے کو تبدیل کرنا ہو اسے منتخب کریں", fontWeight = FontWeight.Bold, color = navy)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("name" to "نام", "barcode" to "بارکوڈ", "code" to "کوڈ").forEach { (key, title) ->
                FilterChip(selected = selectedPart == key, onClick = { selectedPart = key }, label = { Text(title) })
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(enabled = !style.isFixed, onClick = {
                when (selectedPart) {
                    "name" -> onStyle(style.copy(nameSize = (style.nameSize - 1f).coerceAtLeast(7f)))
                    "barcode" -> onStyle(style.copy(barcodeHeight = (style.barcodeHeight - 3f).coerceAtLeast(10f)))
                    else -> onStyle(style.copy(codeSize = (style.codeSize - 1f).coerceAtLeast(6f)))
                }
            }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Remove, null); Text("چھوٹا") }
            OutlinedButton(enabled = !style.isFixed, onClick = {
                when (selectedPart) {
                    "name" -> onStyle(style.copy(nameSize = (style.nameSize + 1f).coerceAtMost(22f)))
                    "barcode" -> onStyle(style.copy(barcodeHeight = (style.barcodeHeight + 3f).coerceAtMost(60f)))
                    else -> onStyle(style.copy(codeSize = (style.codeSize + 1f).coerceAtMost(16f)))
                }
            }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Add, null); Text("بڑا") }
        }
        OutlinedButton(onClick = { onStyle(style.copy(isFixed = !style.isFixed)) }, modifier = Modifier.fillMaxWidth()) {
            Icon(if (style.isFixed) Icons.Default.Lock else Icons.Default.LockOpen, null)
            Text(if (style.isFixed) "ترتیب فکس ہے — تبدیل کرنے کے لیے کھولیں" else "ترتیب فکس کریں")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("پرچیز پرائس دکھائیں")
            Switch(checked = style.showPurchase, onCheckedChange = { onStyle(style.copy(showPurchase = it)) })
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun GeneratedSticker(size: StickerSize, data: LabelData, style: LabelStyle) {
    val ratio = size.width.toFloat() / size.height.toFloat()
    val stickerWidth = if (ratio >= 1f) 310.dp else 260.dp
    Column(
        Modifier.width(stickerWidth).aspectRatio(ratio).background(Color.White, RoundedCornerShape(3.dp))
            .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(3.dp)).padding(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly
    ) {
        Text(data.name, fontSize = style.nameSize.sp, fontWeight = FontWeight.Bold, color = Color.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (style.showPurchase) Text("پرچیز: ${data.purchase}", fontSize = style.purchaseSize.sp, color = Color.Black)
        Text("MRP ${data.retail}", fontSize = style.retailSize.sp, fontWeight = FontWeight.Bold, color = Color.Black)
        BarcodeGraphic(data.code, Modifier.fillMaxWidth().height(style.barcodeHeight.dp.coerceAtMost(60.dp)))
        Text(data.code.chunked(2).joinToString(" "), fontSize = style.codeSize.sp, color = Color.Black, letterSpacing = 1.sp)
    }
}

@Composable
private fun BarcodeGraphic(value: String, modifier: Modifier = Modifier) {
    val matrix = remember(value) {
        MultiFormatWriter().encode(value, BarcodeFormat.CODE_128, 600, 120)
    }
    Canvas(modifier) {
        val module = size.width / matrix.width.toFloat()
        val barHeight = size.height
        for (x in 0 until matrix.width) {
            if (matrix.get(x, 0)) drawRect(Color.Black, Offset(x * module, 0f), Size(module + 0.35f, barHeight))
        }
    }
}

@Composable
private fun SettingsScreen(style: LabelStyle, onStyle: (LabelStyle) -> Unit, onBack: () -> Unit, onBluetooth: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        TopBar("سیٹنگز", onBack = onBack)
        Text("اسٹیکر ڈیزائن", fontWeight = FontWeight.Bold, color = navy, fontSize = 18.sp)
        Text("نام کا سائز: ${style.nameSize.toInt()}")
        Slider(style.nameSize, { onStyle(style.copy(nameSize = it)) }, valueRange = 7f..18f)
        Text("MRP کا سائز: ${style.retailSize.toInt()}")
        Slider(style.retailSize, { onStyle(style.copy(retailSize = it)) }, valueRange = 9f..20f)
        Text("بارکوڈ کی اونچائی: ${style.barcodeHeight.toInt()}")
        Slider(style.barcodeHeight, { onStyle(style.copy(barcodeHeight = it)) }, valueRange = 12f..60f)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("پرچیز پرائس اسٹیکر پر دکھائیں")
            Switch(style.showPurchase, { onStyle(style.copy(showPurchase = it)) })
        }
        Spacer(Modifier.height(22.dp))
        HorizontalDivider()
        Spacer(Modifier.height(18.dp))
        Text("بلوٹوتھ اور پرنٹر", fontWeight = FontWeight.Bold, color = navy, fontSize = 18.sp)
        OutlinedButton(onClick = onBluetooth, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Bluetooth, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(LabelsPrinterManager.connectedName?.let { "منسلک: $it" } ?: "بلوٹوتھ پرنٹر کنیکٹ کریں")
        }
        Text("پہلے فون کی بلوٹوتھ سیٹنگ میں پرنٹر پیئر کریں، پھر یہاں سے کنیکٹ کریں۔", color = Color(0xFF68778C))
    }
}

@Composable
private fun PreviewScreen(size: StickerSize, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(18.dp)) {
        TopBar("Labels", onBack = onBack)
        Text("${size.label} mm", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(Modifier.width(280.dp).aspectRatio(1f).background(Color.White).border(1.dp, Color.LightGray).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
                Text("نمونہ اسٹیکر", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                Text("مصنوعات کا نام", color = Color.Black)
                Text("MRP 320", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                BarcodeGraphic("123456789012", Modifier.fillMaxWidth().height(60.dp))
                Text("123456789012", color = Color.Black)
            }
        }
    }
}
