package com.labels.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

private data class EditorLayer(val bitmap: Bitmap, val x: Float = 0f, val y: Float = 0f, val zoom: Float = 1f, val crop: Boolean = false)

@Composable
fun CustomStickerEditorScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val layers = remember { mutableStateListOf<EditorLayer>() }
    var selectedLayer by remember { mutableIntStateOf(0) }
    var widthText by remember { mutableStateOf("50") }
    var heightText by remember { mutableStateOf("50") }
    var showResize by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf(false) }
    var quantity by remember { mutableStateOf("1") }
    var printing by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    status = "یہ تصویر کھولی نہیں جا سکی۔ دوسری تصویر منتخب کریں۔"
                } else {
                    val sample = maxOf(1, Integer.highestOneBit(maxOf(bounds.outWidth, bounds.outHeight) / 2048))
                    val options = BitmapFactory.Options().apply { inSampleSize = sample }
                    val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                    if (bitmap != null) {
                    layers.add(EditorLayer(bitmap))
                    selectedLayer = layers.lastIndex
                    status = null
                    } else status = "یہ تصویر کھولی نہیں جا سکی۔ دوسری تصویر منتخب کریں۔"
                }
            } catch (e: Exception) { status = "تصویر لوڈ نہیں ہوئی: " + (e.message ?: "نامعلوم خرابی") }
        }
    }

    val width = widthText.toIntOrNull()?.coerceIn(1, 200) ?: 50
    val height = heightText.toIntOrNull()?.coerceIn(1, 200) ?: 50
    val selected = layers.getOrNull(selectedLayer)

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
            Text("Editor", Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1765E8))
            TextButton(onClick = { showResize = true }) { Text("Resize") }
        }
        Text(width.toString() + " × " + height + " mm", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = Color.Gray, fontWeight = FontWeight.SemiBold)
        Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
            BoxWithConstraints(
                Modifier.fillMaxWidth().aspectRatio(width.toFloat() / height.toFloat().coerceAtLeast(1f))
                    .background(Color.White).border(1.dp, Color(0xFF9AA7B8), RoundedCornerShape(2.dp))
            ) {
                val boxWidth = constraints.maxWidth.toFloat()
                val boxHeight = constraints.maxHeight.toFloat()
                layers.forEachIndexed { index, layer ->
                    Image(
                        bitmap = layer.bitmap.asImageBitmap(),
                        contentDescription = "Sticker image " + (index + 1),
                        contentScale = if (layer.crop) ContentScale.Crop else ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            scaleX = layer.zoom; scaleY = layer.zoom
                            translationX = layer.x * boxWidth; translationY = layer.y * boxHeight
                        }
                    )
                }
                if (layers.isEmpty()) {
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Collections, null, tint = Color.LightGray, modifier = Modifier.size(42.dp))
                        Text("Select image from gallery", color = Color.Gray, fontSize = 12.sp)
                    }
                }
            }
        }
        if (layers.isNotEmpty()) {
            Text("Select image to edit", fontSize = 12.sp, color = Color.Gray, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                layers.forEachIndexed { index, layer ->
                    FilterChip(selected = selectedLayer == index, onClick = { selectedLayer = index }, label = { Text("Image " + (index + 1)) })
                }
            }
        }
        OutlinedButton(onClick = { gallery.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Collections, null); Spacer(Modifier.width(5.dp)); Text("Gallery سے تصویر منتخب کریں")
        }
        if (selected != null) {
            Card(Modifier.fillMaxWidth().padding(top = 7.dp).heightIn(max = 230.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Position", fontSize = 12.sp, color = Color.Gray, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        IconButton(onClick = { layers[selectedLayer] = selected.copy(y = (selected.y - 0.04f).coerceAtLeast(-1f)) }) { Icon(Icons.Default.ArrowUpward, "Move up") }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        IconButton(onClick = { layers[selectedLayer] = selected.copy(x = (selected.x - 0.04f).coerceAtLeast(-1f)) }) { Icon(Icons.Default.ArrowBack, "Move left") }
                        IconButton(onClick = { layers[selectedLayer] = selected.copy(x = (selected.x + 0.04f).coerceAtMost(1f)) }) { Icon(Icons.Default.ArrowForward, "Move right") }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        IconButton(onClick = { layers[selectedLayer] = selected.copy(y = (selected.y + 0.04f).coerceAtMost(1f)) }) { Icon(Icons.Default.ArrowDownward, "Move down") }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ZoomOut, null, tint = Color(0xFF1765E8))
                        Slider(value = selected.zoom, onValueChange = { layers[selectedLayer] = selected.copy(zoom = it) }, valueRange = 0.25f..3f, modifier = Modifier.weight(1f))
                        Icon(Icons.Default.ZoomIn, null, tint = Color(0xFF1765E8))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { layers[selectedLayer] = selected.copy(crop = !selected.crop) }, modifier = Modifier.weight(1f)) {
                            Text(if (selected.crop) "Fit image" else "Crop / Fill")
                        }
                        OutlinedButton(onClick = {
                            if (!selected.bitmap.isRecycled) selected.bitmap.recycle()
                            layers.removeAt(selectedLayer); selectedLayer = (selectedLayer - 1).coerceAtLeast(0)
                        }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Delete, null); Text("Remove") }
                    }
                }
            }
        }
        status?.let { Text(it, color = Color(0xFFB42318), fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp)) }
        Button(onClick = {
            if (layers.isEmpty()) status = "Please select an image first."
            else try {
                previewBitmap = renderEditorBitmap(layers.toList(), width, height)
                quantity = "1"; preview = true; status = null
            } catch (e: Exception) { status = e.message ?: "Could not prepare preview." }
        }, enabled = layers.isNotEmpty() && !printing, modifier = Modifier.fillMaxWidth().padding(top = 7.dp).height(50.dp), shape = RoundedCornerShape(13.dp)) {
            Text("Print", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }

    if (showResize) {
        AlertDialog(onDismissRequest = { showResize = false }, title = { Text("Sticker size (mm)") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(widthText, { widthText = it.filter(Char::isDigit).take(3) }, label = { Text("Width (mm)") }, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                OutlinedTextField(heightText, { heightText = it.filter(Char::isDigit).take(3) }, label = { Text("Height (mm)") }, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
            } },
            confirmButton = { TextButton(onClick = {
                val w = widthText.toIntOrNull(); val h = heightText.toIntOrNull()
                if (w != null && h != null && w in 1..200 && h in 1..200) showResize = false else status = "Enter a size from 1 to 200 mm."
            }) { Text("Apply") } },
            dismissButton = { TextButton(onClick = { showResize = false }) { Text("Cancel") } }
        )
    }

    if (preview && previewBitmap != null) {
        Dialog(onDismissRequest = { if (!printing) { preview = false; previewBitmap?.recycle(); previewBitmap = null } }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxWidth().padding(horizontal = 18.dp), shape = RoundedCornerShape(22.dp), color = Color.White, shadowElevation = 12.dp) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Print Preview", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1765E8))
                    Text(width.toString() + " × " + height + " mm", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = Color.Gray)
                    Box(Modifier.fillMaxWidth().heightIn(max = 270.dp), contentAlignment = Alignment.Center) {
                        Image(previewBitmap!!.asImageBitmap(), null, modifier = Modifier.fillMaxWidth().heightIn(max = 250.dp), contentScale = ContentScale.Fit)
                    }
                    Text("Number of copies", fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(quantity, { quantity = it.filter(Char::isDigit).take(3) }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number))
                    Button(onClick = {
                        val copies = quantity.toIntOrNull()?.coerceIn(1, 999) ?: 1
                        printing = true
                        val image = previewBitmap!!
                        Thread {
                            try {
                                val result = LabelsPrinterManager.printCustomBitmap(context, image, width, height, copies)
                                context.mainExecutor.execute {
                                    saveEditorRecent(context, image, width, height)
                                    printing = false; status = result; preview = false
                                    previewBitmap?.recycle(); previewBitmap = null
                                }
                            } catch (e: Exception) {
                                context.mainExecutor.execute { printing = false; status = e.message ?: "Printing failed." }
                            }
                        }.start()
                    }, enabled = !printing, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                        Text(if (printing) "Sending to printer..." else "Print")
                    }
                    OutlinedButton(onClick = { if (!printing) { preview = false; previewBitmap?.recycle(); previewBitmap = null } }, enabled = !printing, modifier = Modifier.fillMaxWidth()) { Text("Back to Editor") }
                }
            }
        }
    }
}

private fun renderEditorBitmap(layers: List<EditorLayer>, widthMm: Int, heightMm: Int): Bitmap {
    val w = (widthMm / 25.4f * 203f).toInt().coerceAtLeast(1)
    val h = (heightMm / 25.4f * 203f).toInt().coerceAtLeast(1)
    val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(result); canvas.drawColor(AndroidColor.WHITE)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    layers.forEach { layer ->
        val b = layer.bitmap
        val fit = if (layer.crop) max(w.toFloat() / b.width, h.toFloat() / b.height) else min(w.toFloat() / b.width, h.toFloat() / b.height)
        val dw = b.width * fit * layer.zoom; val dh = b.height * fit * layer.zoom
        val left = (w - dw) / 2f + layer.x * w; val top = (h - dh) / 2f + layer.y * h
        val save = canvas.save(); canvas.clipRect(0f, 0f, w.toFloat(), h.toFloat())
        canvas.drawBitmap(b, null, RectF(left, top, left + dw, top + dh), paint)
        canvas.restoreToCount(save)
    }
    return result
}

private fun saveEditorRecent(context: android.content.Context, bitmap: Bitmap, width: Int, height: Int) {
    try {
        val dir = File(context.filesDir, "editor_recent").apply { mkdirs() }
        val file = File(dir, "editor_" + System.currentTimeMillis() + ".png")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val prefs = context.getSharedPreferences("labels_editor_recent", 0)
        val array = org.json.JSONArray(prefs.getString("items", "[]"))
        val next = org.json.JSONArray()
        next.put(org.json.JSONObject().apply { put("path", file.absolutePath); put("width", width); put("height", height); put("time", System.currentTimeMillis()) })
        for (i in 0 until minOf(array.length(), 19)) next.put(array.getJSONObject(i))
        prefs.edit().putString("items", next.toString()).apply()
    } catch (_: Exception) { }
}
