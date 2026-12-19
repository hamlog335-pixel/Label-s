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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Delete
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private data class StickerSize(val label: String, val width: Int, val height: Int)
private val sizes = listOf(
    StickerSize("30 × 19", 30, 19),
    StickerSize("38 × 28", 38, 28)
)
private data class LabelData(val name: String, val purchase: String, val retail: String, val code: String)
private data class RecentSticker(
    val data: LabelData,
    val width: Int,
    val height: Int,
    val kind: String = "automatic",
    val id: String = System.currentTimeMillis().toString(),
    val editorImagePath: String? = null,
    val editorDesignPath: String? = null,
    val timestamp: Long = System.currentTimeMillis()
) { val sizeLabel: String get() = "$width × $height" }
private data class LabelStyle(
    val nameSize: Float = 14f,
    val purchaseSize: Float = 8f,
    val retailSize: Float = 16f,
    val barcodeHeight: Float = 28f,
    val codeSize: Float = 8f,
    val isFixed: Boolean = false
)

private val navy = Color(0xFF1765E8)
private val page = Color(0xFFF7F9FD)
private val lightBlue = Color(0xFFEAF2FF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.rgb(234, 242, 255)
        window.navigationBarColor = android.graphics.Color.rgb(247, 249, 253)
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
        setContent { LabelsApp() }
    }
}

@Composable
private fun LabelsApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("labels_recent", 0) }
    var selected by remember { mutableStateOf<StickerSize?>(null) }
    var label by remember { mutableStateOf<LabelData?>(null) }
    var formName by remember { mutableStateOf("") }
    var formPurchase by remember { mutableStateOf("") }
    var formRetail by remember { mutableStateOf("") }
    var recentItems by remember {
        mutableStateOf<List<RecentSticker>>(run {
            val saved = mutableListOf<RecentSticker>()
            try {
                val raw = prefs.getString("recent_history", null)
                if (!raw.isNullOrBlank()) {
                    val array = org.json.JSONArray(raw)
                    for (i in 0 until minOf(array.length(), 20)) {
                        val item = array.getJSONObject(i)
                        val width = item.optInt("width", 30)
                        val height = item.optInt("height", 19)
                        saved.add(RecentSticker(
                            LabelData(item.optString("name"), item.optString("purchase"), item.optString("retail"), item.optString("code")),
                            width, height,
                            id = item.optString("id", "auto_${i}_${item.optString("code")}"),
                            timestamp = item.optLong("time", 0L)
                        ))
                    }
                } else if (prefs.getBoolean("has_recent", false)) {
                    saved.add(RecentSticker(
                        LabelData(
                            prefs.getString("recent_name", "") ?: "",
                            prefs.getString("recent_purchase", "") ?: "",
                            prefs.getString("recent_retail", "") ?: "",
                            prefs.getString("recent_code", "") ?: ""
                        ),
                        prefs.getInt("recent_width", 30),
                        prefs.getInt("recent_height", 19)
                    ))
                }
            } catch (_: Exception) { }
            try {
                val editorPrefs = context.getSharedPreferences("labels_editor_recent", 0)
                val editorArray = org.json.JSONArray(editorPrefs.getString("items", "[]"))
                for (i in 0 until editorArray.length()) {
                    val item = editorArray.getJSONObject(i)
                    val imagePath = item.optString("path").takeIf { it.isNotBlank() }
                    if (imagePath != null) {
                        val time = item.optLong("time", 0L)
                        saved.add(RecentSticker(
                            LabelData("Editor Design", "", "", imagePath),
                            item.optInt("width", 50),
                            item.optInt("height", 50),
                            kind = "editor",
                            id = "editor_$time",
                            editorImagePath = imagePath,
                            editorDesignPath = item.optString("designPath").takeIf { it.isNotBlank() },
                            timestamp = time
                        ))
                    }
                }
            } catch (_: Exception) { }
            saved.sortedByDescending { it.timestamp }.take(20)
        })
    }
    var editorDesignToOpen by remember { mutableStateOf<String?>(null) }
    var editorImageToOpen by remember { mutableStateOf<String?>(null) }
    var screen by remember { mutableStateOf("home") }
    var settings by remember { mutableStateOf(false) }
    var style by remember { mutableStateOf(LabelStyle()) }
    var showPrinterDialog by remember { mutableStateOf(false) }
    var showExitDialog by remember { mutableStateOf(false) }
    var printerName by remember { mutableStateOf(LabelsPrinterManager.connectedName) }
    var showCustomDialog by remember { mutableStateOf(false) }
    var customWidth by remember { mutableStateOf("30") }
    var customHeight by remember { mutableStateOf("19") }

    BackHandler(enabled = true) {
        if (settings) settings = false
        else when (screen) {
            "result" -> screen = "form"
            "form" -> { screen = "home"; selected = null }
            "recent" -> screen = "home"
            "home" -> showExitDialog = true
            else -> screen = "home"
        }
    }

    MaterialTheme(colorScheme = lightColorScheme(primary = navy, background = page, surface = Color.White)) {
        Surface(Modifier.fillMaxSize(), color = page) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)) {
                if (settings) {
                    SettingsScreen(style = style, onStyle = { style = it }, onBack = { settings = false }, onBluetooth = { showPrinterDialog = true })
                } else when (screen) {
                    "home" -> HomeScreen(
                        onSelect = {
                            selected = it
                            formName = ""; formPurchase = ""; formRetail = ""
                            screen = "form"
                        },
                        onCustom = { customWidth = "30"; customHeight = "19"; showCustomDialog = true },
                        onRecentPage = { screen = "recent" },
                        onEditorPage = { screen = "editor" },
                        onSettings = { settings = true }
                    )
                    "form" -> InputScreen(
                        size = selected!!,
                        name = formName,
                        purchase = formPurchase,
                        retail = formRetail,
                        onNameChange = { formName = it },
                        onPurchaseChange = { formPurchase = it },
                        onRetailChange = { formRetail = it },
                        onBack = { screen = "home"; selected = null },
                        onGenerate = { name, purchase, retail ->
                            // Build the barcode from today's date and the full purchase price.
                            // ddMMyy always keeps day and month as two digits and updates automatically.
                            val datePart = SimpleDateFormat("ddMMyy", Locale.US).format(Date())
                            val pricePart = purchase.filter(Char::isDigit).ifBlank { "00" }
                            val code = datePart + pricePart
                            val newLabel = LabelData(name, purchase, retail, code)
                            label = newLabel
                            val recentEntry = RecentSticker(newLabel, selected!!.width, selected!!.height, id = "auto_${System.currentTimeMillis()}")
                            recentItems = (listOf(recentEntry) + recentItems).sortedByDescending { it.timestamp }.take(20)
                            val historyJson = org.json.JSONArray()
                            recentItems.filter { it.kind == "automatic" }.forEach { entry ->
                                historyJson.put(org.json.JSONObject().apply {
                                    put("name", entry.data.name)
                                    put("purchase", entry.data.purchase)
                                    put("retail", entry.data.retail)
                                    put("code", entry.data.code)
                                    put("width", entry.width)
                                    put("height", entry.height)
                                    put("id", entry.id)
                                    put("time", entry.timestamp)
                                })
                            }
                            prefs.edit()
                                .putBoolean("has_recent", true)
                                .putString("recent_history", historyJson.toString())
                                .putString("recent_name", name)
                                .putString("recent_purchase", purchase)
                                .putString("recent_retail", retail)
                                .putString("recent_code", code)
                                .putInt("recent_width", selected!!.width)
                                .putInt("recent_height", selected!!.height)
                                .apply()
                            screen = "result"
                        }
                    )
                    "result" -> GeneratedResultScreen(
                        size = selected!!, data = label!!, style = style,
                        onBack = { screen = "form" },
                        onEdit = { screen = "form" },
                        onClear = {
                            label = null; formName = ""; formPurchase = ""; formRetail = ""
                            screen = "form"
                        }
                    )
                    "recent" -> RecentScreen(
                        recentItems = recentItems.sortedByDescending { it.timestamp },
                        onBack = { screen = "home" },
                        onRecent = { item ->
                            if (item.kind == "editor") {
                                editorDesignToOpen = item.editorDesignPath
                                editorImageToOpen = item.editorImagePath
                                screen = "editor"
                            } else {
                                selected = StickerSize(item.sizeLabel, item.width, item.height)
                                label = item.data
                                formName = item.data.name
                                formPurchase = item.data.purchase
                                formRetail = item.data.retail
                                screen = "result"
                            }
                        },
                        onDelete = { item ->
                            recentItems = recentItems.filterNot { it.id == item.id }
                            if (item.kind == "automatic") {
                                val historyJson = org.json.JSONArray()
                                recentItems.filter { it.kind == "automatic" }.take(20).forEach { entry ->
                                    historyJson.put(org.json.JSONObject().apply {
                                        put("name", entry.data.name); put("purchase", entry.data.purchase)
                                        put("retail", entry.data.retail); put("code", entry.data.code)
                                        put("width", entry.width); put("height", entry.height)
                                        put("id", entry.id); put("time", entry.timestamp)
                                    })
                                }
                                prefs.edit().putString("recent_history", historyJson.toString())
                                    .putBoolean("has_recent", historyJson.length() > 0).apply()
                            } else {
                                val editorPrefs = context.getSharedPreferences("labels_editor_recent", 0)
                                val array = org.json.JSONArray(editorPrefs.getString("items", "[]"))
                                val next = org.json.JSONArray()
                                for (i in 0 until array.length()) {
                                    val entry = array.getJSONObject(i)
                                    if (entry.optString("path") != item.editorImagePath) next.put(entry)
                                }
                                editorPrefs.edit().putString("items", next.toString()).apply()
                                item.editorImagePath?.let { java.io.File(it).delete() }
                                item.editorDesignPath?.let { java.io.File(it).delete() }
                            }
                        },
                        onEdit = { item ->
                            if (item.kind == "editor") {
                                editorDesignToOpen = item.editorDesignPath
                                editorImageToOpen = item.editorImagePath
                                screen = "editor"
                            } else {
                                selected = StickerSize(item.sizeLabel, item.width, item.height)
                                label = item.data
                                formName = item.data.name
                                formPurchase = item.data.purchase
                                formRetail = item.data.retail
                                screen = "result"
                            }
                        },
                        onClearAll = {
                            recentItems.filter { it.kind == "editor" }.forEach { item ->
                                item.editorImagePath?.let { java.io.File(it).delete() }
                                item.editorDesignPath?.let { java.io.File(it).delete() }
                            }
                            recentItems = emptyList()
                            prefs.edit().clear().apply()
                            context.getSharedPreferences("labels_editor_recent", 0).edit().putString("items", "[]").apply()
                        }
                    )
                    "editor" -> EditorScreen(
                        initialDesignPath = editorDesignToOpen,
                        initialImagePath = editorImageToOpen,
                        onBack = { editorDesignToOpen = null; editorImageToOpen = null; screen = "home" }
                    )
                    else -> HomeScreen(
                        onSelect = { selected = it; screen = "form" },
                        onCustom = { showCustomDialog = true },
                        onRecentPage = { screen = "recent" },
                        onEditorPage = { screen = "editor" },
                        onSettings = { settings = true }
                    )
                }
            }
            if (showCustomDialog) {
                AlertDialog(
                    onDismissRequest = { showCustomDialog = false },
                    title = { Text("Custom label size") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = customWidth,
                                onValueChange = { customWidth = it.filter(Char::isDigit).take(3) },
                                label = { Text("Width (mm)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                            OutlinedTextField(
                                value = customHeight,
                                onValueChange = { customHeight = it.filter(Char::isDigit).take(3) },
                                label = { Text("Length / Height (mm)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            val w = customWidth.toIntOrNull()
                            val h = customHeight.toIntOrNull()
                            if (w != null && h != null && w in 1..200 && h in 1..200) {
                                selected = StickerSize("$w × $h", w, h)
                                formName = ""; formPurchase = ""; formRetail = ""
                                showCustomDialog = false
                                screen = "form"
                            } else {
                                android.widget.Toast.makeText(context, "Enter a size from 1 to 200 mm", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }) { Text("Continue") }
                    },
                    dismissButton = { TextButton(onClick = { showCustomDialog = false }) { Text("Cancel") } }
                )
            }
            if (showExitDialog) {
                AlertDialog(
                    onDismissRequest = { showExitDialog = false },
                    containerColor = lightBlue,
                    titleContentColor = Color.Black,
                    textContentColor = Color.Black,
                    shape = RoundedCornerShape(24.dp),
                    title = { Text("Exit Labels?", fontWeight = FontWeight.Bold) },
                    text = { Text("Do you want to close the app?") },
                    confirmButton = {
                        Button(
                            onClick = {
                                showExitDialog = false
                                (context as? ComponentActivity)?.finish()
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = navy, contentColor = Color.White)
                        ) { Text("Exit", fontWeight = FontWeight.Bold) }
                    },
                    dismissButton = {
                        OutlinedButton(
                            onClick = { showExitDialog = false },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = navy)
                        ) { Text("Cancel", fontWeight = FontWeight.Bold) }
                    }
                )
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
        if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
        Text(title, Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = navy)
        if (onSettings != null) IconButton(onClick = onSettings) {
            Icon(Icons.Default.Settings, contentDescription = "Settings", tint = navy)
        }
    }
}

@Composable
private fun HomeScreen(onSelect: (StickerSize) -> Unit, onCustom: () -> Unit, onRecentPage: () -> Unit, onEditorPage: () -> Unit, onSettings: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.LocalOffer, null, tint = navy, modifier = Modifier.size(38.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Label Sticker", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF17233D))
                Text("Design • Customize • Print", fontSize = 11.sp, color = Color.Gray)
            }
            IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, contentDescription = "Settings", tint = navy) }
        }
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = navy)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Create Your Label Sticker", fontSize = 23.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("Choose a size below to create and print.", fontSize = 13.sp, color = Color.White)
            }
        }
        Text("Choose Label Size", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF17233D))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            sizes.forEach { item ->
                Card(onClick = { onSelect(item) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(15.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 13.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(item.label, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = navy)
                        Text("mm", fontSize = 11.sp, color = Color.Gray)
                    }
                }
            }
        }
        Card(onClick = onCustom, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Add, null, tint = navy, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Custom Size", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(0xFF17233D))
                    Text("Set your own width and height in mm", fontSize = 11.sp, color = Color.Gray)
                }
                Text("›", fontSize = 26.sp, color = navy)
            }
        }
        Card(onClick = onRecentPage, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.History, null, tint = navy, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Recent", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(0xFF17233D))
                    Text("View recent sticker history", fontSize = 11.sp, color = Color.Gray)
                }
                Text("›", fontSize = 26.sp, color = navy)
            }
        }
        Card(onClick = onEditorPage, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.LocalOffer, null, tint = navy, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Editor", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(0xFF17233D))
                    Text("Open editor", fontSize = 11.sp, color = Color.Gray)
                }
                Text("›", fontSize = 26.sp, color = navy)
            }
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun EditorScreen(initialDesignPath: String? = null, initialImagePath: String? = null, onBack: () -> Unit) {
    CustomStickerEditorScreen(initialDesignPath = initialDesignPath, initialImagePath = initialImagePath, onBack = onBack)
}

@Composable
private fun RecentScreen(
    recentItems: List<RecentSticker>,
    onBack: () -> Unit,
    onRecent: (RecentSticker) -> Unit,
    onDelete: (RecentSticker) -> Unit,
    onEdit: (RecentSticker) -> Unit,
    onClearAll: () -> Unit
) {
    var actionItemId by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<RecentSticker?>(null) }
    var showClearAllConfirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp)) {
        TopBar("Recent History", onBack = onBack)
        if (recentItems.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showClearAllConfirm = true }) {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = navy)
                    Spacer(Modifier.width(4.dp))
                    Text("Clear All", color = navy)
                }
            }
        }
        if (recentItems.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No recent history yet", color = Color.Gray)
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(7.dp), contentPadding = PaddingValues(bottom = 8.dp)) {
                items(recentItems, key = { it.id }) { item ->
                    Card(
                        modifier = Modifier.fillMaxWidth().pointerInput(item.id) {
                            detectTapGestures(
                                onLongPress = { actionItemId = item.id },
                                onTap = { if (actionItemId == item.id) actionItemId = null else onRecent(item) }
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.LocalOffer, null, tint = navy, modifier = Modifier.size(26.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(item.data.name.ifBlank { "Unnamed Sticker" }, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFF17233D), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(if (item.kind == "editor") "Editor • Size: ${item.sizeLabel} mm" else "Size: ${item.sizeLabel} mm", fontSize = 11.sp, color = Color.Gray)
                                    if (item.kind == "automatic") {
                                        Text("Purchase: ${item.data.purchase}  •  MRP: ${item.data.retail}", fontSize = 11.sp, color = Color.Gray)
                                        Text("Code: ${item.data.code}", fontSize = 10.sp, color = Color.Gray)
                                    }
                                }
                                Text("›", fontSize = 26.sp, color = navy)
                            }
                            if (actionItemId == item.id) {
                                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = { actionItemId = null; onEdit(item) }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit", modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp)); Text("Edit")
                                    }
                                    TextButton(onClick = { pendingDelete = item; actionItemId = null }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFB42318), modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp)); Text("Delete", color = Color(0xFFB42318))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = lightBlue,
            titleContentColor = navy,
            textContentColor = Color(0xFF243B53),
            shape = RoundedCornerShape(20.dp),
            title = { Text("Delete item?", fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to delete this item from Recent?") },
            confirmButton = {
                Button(onClick = { onDelete(item); pendingDelete = null }, shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = navy, contentColor = Color.White)) { Text("Yes") }
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingDelete = null }, shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = navy)) { Text("No") }
            }
        )
    }
    if (showClearAllConfirm) {
        AlertDialog(
            onDismissRequest = { showClearAllConfirm = false },
            containerColor = lightBlue,
            titleContentColor = navy,
            textContentColor = Color(0xFF243B53),
            shape = RoundedCornerShape(20.dp),
            title = { Text("Clear Recent History?", fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to delete all items from Recent?") },
            confirmButton = {
                Button(onClick = { onClearAll(); showClearAllConfirm = false }, shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = navy, contentColor = Color.White)) { Text("Yes") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showClearAllConfirm = false }, shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = navy)) { Text("No") }
            }
        )
    }
}

@Composable
private fun InputScreen(
    size: StickerSize,
    name: String,
    purchase: String,
    retail: String,
    onNameChange: (String) -> Unit,
    onPurchaseChange: (String) -> Unit,
    onRetailChange: (String) -> Unit,
    onBack: () -> Unit,
    onGenerate: (String, String, String) -> Unit
) {
    val keyboard = LocalSoftwareKeyboardController.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        TopBar("New Label", onBack = onBack)
        Text("${size.label} mm", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = navy)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(name, onNameChange, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(purchase, onPurchaseChange, Modifier.fillMaxWidth(), label = { Text("Purchase Price") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(retail, onRetailChange, Modifier.fillMaxWidth(), label = { Text("Retail Price / MRP") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = { keyboard?.hide(); onGenerate(name.trim(), purchase.trim(), retail.trim()) },
            Modifier.fillMaxWidth().height(54.dp),
            enabled = name.isNotBlank() && purchase.isNotBlank() && retail.isNotBlank(),
            shape = RoundedCornerShape(14.dp)
        ) { Text("Generate Sticker", fontSize = 16.sp) }
    }
}

@Composable
private fun GeneratedResultScreen(size: StickerSize, data: LabelData, style: LabelStyle, onBack: () -> Unit, onEdit: () -> Unit, onClear: () -> Unit) {
    val context = LocalContext.current
    var preview by remember { mutableStateOf(false) }
    var quantityText by remember { mutableStateOf("1") }
    var printing by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        TopBar("Sticker Preview", onBack = onBack)
        Text("${size.label} mm", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = Color.Gray)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(3.dp)) {
                Box(Modifier.padding(22.dp), contentAlignment = Alignment.Center) { GeneratedSticker(size, data, style) }
            }
        }
        Text("Code: ${data.code.toDigitGroups()}", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = navy, fontWeight = FontWeight.SemiBold)
        status?.let { Text(it, Modifier.fillMaxWidth().padding(vertical = 8.dp), color = Color(0xFF15803D), fontSize = 12.sp, textAlign = TextAlign.Center) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f).height(54.dp), shape = RoundedCornerShape(16.dp)) {
                Text("Edit", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Button(onClick = { preview = true }, modifier = Modifier.weight(1f).height(54.dp), shape = RoundedCornerShape(16.dp)) {
                Text("Print", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
        }
        TextButton(onClick = onClear, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Create Another Label") }
        Spacer(Modifier.height(8.dp))
    }

    if (preview) {
        Dialog(onDismissRequest = { if (!printing) preview = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                shape = RoundedCornerShape(26.dp),
                color = Color.White,
                shadowElevation = 12.dp
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Print Label", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF17233D))
                            Text("Review your label before printing", fontSize = 12.sp, color = Color.Gray)
                        }
                        Button(enabled = !printing, onClick = { preview = false }, shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)) { Text("Close") }
                    }
                    Card(
                        Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF3F6FB))
                    ) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("PRINT PREVIEW", fontSize = 10.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                            GeneratedSticker(size, data, style)
                            Text("${size.label} mm", color = Color.Gray, fontSize = 12.sp)
                        }
                    }
                    Text("Number of copies", fontWeight = FontWeight.SemiBold, color = Color(0xFF17233D))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        OutlinedButton(
                            onClick = { quantityText = ((quantityText.toIntOrNull() ?: 0) - 1).coerceAtLeast(1).toString() },
                            enabled = !printing && (quantityText.toIntOrNull() ?: 0) > 1,
                            modifier = Modifier.height(58.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) { Icon(Icons.Default.Remove, contentDescription = "Decrease copies") }
                        OutlinedTextField(
                            value = quantityText,
                            onValueChange = { quantityText = it.filter(Char::isDigit).take(3) },
                            modifier = Modifier.width(116.dp).height(64.dp).padding(horizontal = 6.dp),
                            singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = navy),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            enabled = !printing,
                        )
                        OutlinedButton(
                            onClick = { quantityText = ((quantityText.toIntOrNull() ?: 0) + 1).coerceAtMost(999).toString() },
                            enabled = !printing && (quantityText.toIntOrNull() ?: 0) < 999,
                            modifier = Modifier.height(58.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) { Icon(Icons.Default.Add, contentDescription = "Increase copies") }
                    }
                    Button(
                        enabled = !printing,
                        onClick = {
                            printing = true
                            Thread {
                                try {
                                    val message = LabelsPrinterManager.printSticker(context, size.width, size.height, data.name, data.purchase, data.retail, data.code, style.nameSize, style.retailSize, style.barcodeHeight, style.codeSize, quantityText.toIntOrNull()?.coerceIn(1, 999) ?: 1)
                                    context.mainExecutor.execute { printing = false; status = "Print Successfully" }
                                } catch (e: Exception) {
                                    context.mainExecutor.execute {
                                        printing = false
                                        val detail = e.message.orEmpty()
                                        status = when {
                                            detail.contains("bluetooth", true) || detail.contains("reconnect", true) || detail.contains("paired printer", true) -> "Bluetooth Connection Not Available"
                                            detail.contains("printer", true) || detail.contains("connection", true) -> "Printer Not Available"
                                            else -> "Print Failed"
                                        }
                                    }
                                }
                            }.start()
                        },
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                        shape = RoundedCornerShape(15.dp)
                    ) {
                        Text(if (printing) "Sending to printer..." else "Print", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                    status?.let { message ->
                        Text(message, Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            color = if (message == "Print Successfully") Color(0xFF15803D) else Color(0xFFDC2626))
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorScreen(size: StickerSize, data: LabelData, style: LabelStyle, onBack: () -> Unit, onStyle: (LabelStyle) -> Unit) {
    var selectedPart by remember { mutableStateOf("name") }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        TopBar("Sticker Editor", onBack = onBack)
        Text("${size.label} mm", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = Color.Gray)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            GeneratedSticker(size, data, style)
        }
        Text("Select an item to customize", fontWeight = FontWeight.Bold, color = navy)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("name" to "Name", "barcode" to "Barcode", "code" to "Code").forEach { (key, title) ->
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
            }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Remove, null); Text("Smaller") }
            OutlinedButton(enabled = !style.isFixed, onClick = {
                when (selectedPart) {
                    "name" -> onStyle(style.copy(nameSize = (style.nameSize + 1f).coerceAtMost(22f)))
                    "barcode" -> onStyle(style.copy(barcodeHeight = (style.barcodeHeight + 3f).coerceAtMost(60f)))
                    else -> onStyle(style.copy(codeSize = (style.codeSize + 1f).coerceAtMost(16f)))
                }
            }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Add, null); Text("Larger") }
        }
        OutlinedButton(onClick = { onStyle(style.copy(isFixed = !style.isFixed)) }, modifier = Modifier.fillMaxWidth()) {
            Icon(if (style.isFixed) Icons.Default.Lock else Icons.Default.LockOpen, null)
            Text(if (style.isFixed) "Layout locked — tap to unlock" else "Lock Layout")
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun GeneratedSticker(size: StickerSize, data: LabelData, style: LabelStyle) {
    val ratio = size.width.toFloat() / size.height.toFloat()
    val bitmap = remember(size.width, size.height, data.name, data.retail, data.code, style.nameSize, style.retailSize, style.barcodeHeight, style.codeSize) {
        createStickerBitmap(size.width, size.height, data.name, data.retail, data.code, style.nameSize, style.retailSize, style.barcodeHeight, style.codeSize)
    }
    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = "Sticker preview",
        modifier = Modifier.fillMaxWidth().aspectRatio(ratio).padding(0.dp),
        contentScale = ContentScale.FillBounds
    )
}

private fun String.toDigitGroups(): String = this.map { it.toString() }.joinToString(" ")

internal fun createStickerBitmap(
    widthMm: Int,
    heightMm: Int,
    name: String,
    retail: String,
    code: String,
    nameSize: Float,
    retailSize: Float,
    barcodeHeight: Float,
    codeSize: Float
): android.graphics.Bitmap {
    // Render at the printer's native 203 dpi. Text is antialiased; barcode modules
    // are drawn as hard black rectangles so they remain crisp when printed.
    val dpi = 203f
    val width = (widthMm / 25.4f * dpi).toInt().coerceAtLeast(1)
    val height = (heightMm / 25.4f * dpi).toInt().coerceAtLeast(1)
    val bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    canvas.drawColor(android.graphics.Color.WHITE)

    val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.SUBPIXEL_TEXT_FLAG).apply {
        color = android.graphics.Color.BLACK
        textAlign = android.graphics.Paint.Align.CENTER
        typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        isFilterBitmap = false
    }
    val shortSide = minOf(width, height).toFloat()
    val maxTextWidth = width * 0.94f

    // Slightly enlarge the Urdu item name while keeping it centered.
    textPaint.textSize = (shortSide * 0.16f * (nameSize / 11f)).coerceIn(8f, shortSide * 0.22f)
    if (name.isNotEmpty() && textPaint.measureText(name) > maxTextWidth) {
        textPaint.textSize *= maxTextWidth / textPaint.measureText(name)
    }
    canvas.drawText(name, width / 2f, height * 0.225f, textPaint)

    // Move MRP a little closer to the barcode without touching its bars.
    textPaint.textSize = (shortSide * 0.13f * (retailSize / 13f)).coerceIn(8f, shortSide * 0.19f)
    val priceText = "MRP $retail"
    if (textPaint.measureText(priceText) > maxTextWidth) {
        textPaint.textSize *= maxTextWidth / textPaint.measureText(priceText)
    }
    canvas.drawText(priceText, width / 2f, height * 0.455f, textPaint)

    // Keep the machine-readable barcode payload unchanged (no spaces).
    val barcodeWidth = (width * 0.95f).toInt().coerceAtLeast(80)
    val barcodeH = (height * 0.33f * (barcodeHeight / 28f)).toInt()
        .coerceIn(12, (height * 0.40f).toInt().coerceAtLeast(12))
    val hints = mapOf(com.google.zxing.EncodeHintType.MARGIN to 8)
    val matrix = com.google.zxing.MultiFormatWriter().encode(
        code, com.google.zxing.BarcodeFormat.CODE_128, barcodeWidth, barcodeH, hints
    )
    val barcodeTop = height * 0.48f
    val barcodeDisplayHeight = height * 0.33f
    val left = (width - matrix.width) / 2f
    val modulePaint = android.graphics.Paint().apply {
        color = android.graphics.Color.BLACK
        style = android.graphics.Paint.Style.FILL
        isAntiAlias = false
        isFilterBitmap = false
        isDither = false
    }
    // Draw contiguous module runs directly; do not rescale a soft bitmap.
    for (x in 0 until matrix.width) {
        var y = 0
        while (y < matrix.height) {
            if (matrix[x, y]) {
                val runStart = y
                while (y < matrix.height && matrix[x, y]) y++
                val top = barcodeTop + runStart.toFloat() / matrix.height * barcodeDisplayHeight
                val bottom = barcodeTop + y.toFloat() / matrix.height * barcodeDisplayHeight
                canvas.drawRect(left + x, top, left + x + 1f, bottom, modulePaint)
            } else {
                y++
            }
        }
    }

    val humanCode = code.toDigitGroups()
    textPaint.textSize = (shortSide * 0.095f * (codeSize / 8f)).coerceIn(7f, shortSide * 0.15f)
    // Fit the readable digits exactly across the barcode width. The horizontal
    // scale is recalculated from the actual text, so short and long codes adapt.
    val measuredCodeWidth = textPaint.measureText(humanCode).coerceAtLeast(1f)
    textPaint.textScaleX = (width * 0.78f) / measuredCodeWidth
    canvas.drawText(humanCode, width / 2f, height * 0.965f, textPaint)
    textPaint.textScaleX = 1f
    return bitmap
}

@Composable
private fun SettingsScreen(style: LabelStyle, onStyle: (LabelStyle) -> Unit, onBack: () -> Unit, onBluetooth: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("labels_app_settings", 0) }
    remember { if (!prefs.getBoolean("print_density_v62_migrated", false)) { if (prefs.getInt("print_density", 14) == 14) prefs.edit().putInt("print_density", 16).apply(); prefs.edit().putBoolean("print_density_v62_migrated", true).apply() } }
    var direction by remember { mutableStateOf(prefs.getString("print_direction", "Top to bottom") ?: "Top to bottom") }
    var speed by remember { mutableStateOf(prefs.getString("print_speed", "4.0") ?: "4.0") }
    var density by remember { mutableStateOf(prefs.getInt("print_density", 16).toString()) }
    var sensor by remember { mutableStateOf(prefs.getString("sensor_type", "Direct Thermal") ?: "Direct Thermal") }
    var media by remember { mutableStateOf(prefs.getString("media_type", "GAP") ?: "GAP") }
    var margin by remember { mutableStateOf(prefs.getString("print_margin", "0:0") ?: "0:0") }
    var printerOffset by remember { mutableStateOf(prefs.getString("printer_offset", "1") ?: "1") }
    var tearOffset by remember { mutableStateOf(prefs.getString("tear_offset", "1") ?: "1") }
    var autoCounting by remember { mutableStateOf(prefs.getInt("auto_counting", 1).toString()) }
    var cutting by remember { mutableStateOf(prefs.getString("cutting_option", "Tear off") ?: "Tear off") }
    var keepConnection by remember { mutableStateOf(prefs.getString("connection_option", "Enable keep connection") ?: "Enable keep connection") }
    var saved by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var printerConnected by remember { mutableStateOf(LabelsPrinterManager.isConnected()) }
    var printerDisplayName by remember { mutableStateOf(LabelsPrinterManager.connectedName) }

    LaunchedEffect(Unit) {
        while (true) {
            if (!LabelsPrinterManager.isConnected()) {
                try {
                    withContext(Dispatchers.IO) { LabelsPrinterManager.reconnectSaved(context) }
                } catch (_: Exception) { }
            }
            printerConnected = LabelsPrinterManager.isConnected()
            printerDisplayName = LabelsPrinterManager.connectedName
            delay(5000)
        }
    }

    fun persist() {
        prefs.edit()
            .putString("print_direction", direction)
            .putString("print_speed", speed)
            .putInt("print_density", density.toIntOrNull() ?: 16)
            .putString("sensor_type", sensor)
            .putString("media_type", media)
            .putString("print_margin", margin)
            .putString("printer_offset", printerOffset)
            .putString("tear_offset", tearOffset)
            .putInt("auto_counting", autoCounting.toIntOrNull() ?: 1)
            .putString("cutting_option", cutting)
            .putString("connection_option", keepConnection)
            .apply()
        saved = true
    }

    Column(Modifier.fillMaxSize()) {
        TopBar("Settings", onBack = onBack)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {

        SettingsSectionTitle("Bluetooth & Printer")
        Card(onClick = onBluetooth, modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Bluetooth, contentDescription = null, tint = navy, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Bluetooth printer", fontWeight = FontWeight.Bold)
                    Text(
                        if (printerConnected) "Online: ${printerDisplayName ?: "Printer connected"}" else "Offline: Printer not connected",
                        color = if (printerConnected) Color(0xFF15803D) else Color(0xFFDC2626),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text("Open", color = navy)
            }
        }

        SettingsSectionTitle("Label settings")
        SettingsChoiceRow("Print direction", direction, listOf("Top to bottom", "Bottom to top", "Left to right", "Right to left")) { direction = it }

        SettingsSectionTitle("Print options")
        SettingsChoiceRow("Print speed (IPS)", speed, listOf("2.5", "3.0", "4.0", "5.0", "6.0")) { speed = it }
        SettingsValueRow("Printing density", density, { density = it.filter(Char::isDigit).take(2) }, "14")

        var advancedExpanded by remember { mutableStateOf(false) }
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF555555)),
            shape = RoundedCornerShape(2.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().clickable { advancedExpanded = !advancedExpanded }.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Advanced Printing Options", Modifier.weight(1f), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Icon(if (advancedExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = if (advancedExpanded) "Collapse" else "Expand", tint = Color.White)
            }
            AnimatedVisibility(visible = advancedExpanded) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SettingsChoiceRow("Sensor type", sensor, listOf("Direct Thermal", "Thermal Transfer")) { sensor = it }
                    SettingsChoiceRow("Media type", media, listOf("GAP", "Black Mark", "Continuous")) { media = it }
                    SettingsValueRow("Margin (left:right)", margin, { margin = it.filter { ch -> ch.isDigit() || ch == ':' }.take(9) }, "0:0")
                    SettingsValueRow("Printer offset", printerOffset, { printerOffset = it.filter { ch -> ch.isDigit() || ch == '-' }.take(5) }, "1")
                    SettingsValueRow("Tear-off/cutter offset", tearOffset, { tearOffset = it.filter { ch -> ch.isDigit() || ch == '-' }.take(5) }, "1")
                    SettingsValueRow("Auto counting", autoCounting, { autoCounting = it.filter(Char::isDigit).take(3) }, "1")
                    SettingsChoiceRow("Cutting option", cutting, listOf("Tear off", "Cut", "None")) { cutting = it }
                    SettingsChoiceRow("Connection option", keepConnection, listOf("Enable keep connection", "Disable keep connection")) { keepConnection = it }
                }
            }
        }

        Button(onClick = {
            val valid = (density.toIntOrNull() ?: 0) in 1..20 &&
                (autoCounting.toIntOrNull() ?: 0) in 0..999 &&
                margin.count { it == ':' } == 1
            if (valid) {
                persist()
                android.widget.Toast.makeText(context, "Printer settings saved", android.widget.Toast.LENGTH_SHORT).show()
            } else {
                android.widget.Toast.makeText(context, "Please check the entered values", android.widget.Toast.LENGTH_SHORT).show()
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Save settings") }
        if (saved) Text("Settings saved on this device", color = Color(0xFF15803D), fontSize = 12.sp)
        OutlinedButton(onClick = { showResetConfirm = true }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFB42318))) { Text("Reset to Defaults") }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(10.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text("Developer information", color = navy, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(3.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("App name", color = Color.Gray, fontSize = 11.sp)
                    Text("Labels", color = Color.DarkGray, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Developer", color = Color.Gray, fontSize = 11.sp)
                    Text("Ameer Bin Meer", color = Color.DarkGray, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Version", color = Color.Gray, fontSize = 11.sp)
                    Text(BuildConfig.VERSION_NAME, color = Color.DarkGray, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        }
    }
    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset settings?") },
            text = { Text("All printer settings will return to their default values.") },
            confirmButton = {
                TextButton(onClick = {
                    direction = "Top to bottom"; speed = "4.0"; density = "16"
                    sensor = "Direct Thermal"; media = "GAP"; margin = "0:0"
                    printerOffset = "1"; tearOffset = "1"; autoCounting = "1"
                    cutting = "Tear off"; keepConnection = "Enable keep connection"
                    prefs.edit().clear()
                        .putString("print_direction", direction).putString("print_speed", speed)
                        .putInt("print_density", 16).putString("sensor_type", sensor)
                        .putString("media_type", media).putString("print_margin", margin)
                        .putString("printer_offset", printerOffset).putString("tear_offset", tearOffset)
                        .putInt("auto_counting", 1).putString("cutting_option", cutting)
                        .putString("connection_option", keepConnection)
                        .putBoolean("print_density_v62_migrated", true).apply()
                    saved = false
                    showResetConfirm = false
                    android.widget.Toast.makeText(context, "Settings restored to defaults", android.widget.Toast.LENGTH_SHORT).show()
                }) { Text("Reset", color = Color(0xFFB42318)) }
            },
            dismissButton = { TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SettingsSectionTitle(title: String) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF555555)), shape = RoundedCornerShape(2.dp)) {
        Text(title, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SettingsValueRow(title: String, value: String, onValueChange: (String) -> Unit, placeholder: String) {
    Row(Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 14.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = Color(0xFF555555), fontSize = 14.sp)
        OutlinedTextField(value, onValueChange, Modifier.width(132.dp), singleLine = true, placeholder = { Text(placeholder) })
    }
}

@Composable
private fun SettingsChoiceRow(title: String, value: String, options: List<String>, onSelected: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Row(Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), color = Color(0xFF555555), fontSize = 14.sp)
            TextButton(onClick = { expanded = true }) { Text(value, color = Color(0xFF555555)) }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { option -> DropdownMenuItem(text = { Text(option) }, onClick = { onSelected(option); expanded = false }) }
            }
        }
        HorizontalDivider(color = Color(0xFFE0E0E0))
    }
}

@Composable
private fun PreviewScreen(size: StickerSize, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(18.dp)) {
        TopBar("Labels", onBack = onBack)
        Text("${size.label} mm", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                Modifier.width(280.dp).aspectRatio(1f)
                    .background(Color.White)
                    .border(1.dp, Color.LightGray)
            )
        }
    }
}
