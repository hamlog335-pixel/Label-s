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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.delay

private data class EditorLayer(val bitmap: Bitmap, val text: String? = null, val x: Float = 0f, val y: Float = 0f, val zoom: Float = 1f, val crop: Boolean = false, val rotation: Float = 0f, val fontSize: Float = 32f, val bold: Boolean = true, val textAlign: Int = 1, val fontKey: String = "jameel")

@Composable
fun CustomStickerEditorScreen(initialDesignPath: String? = null, initialImagePath: String? = null, onBack: () -> Unit) {
    val context = LocalContext.current
    val layers = remember { mutableStateListOf<EditorLayer>() }
    var selectedLayer by remember { mutableIntStateOf(0) }
    var widthText by remember { mutableStateOf("50") }
    var heightText by remember { mutableStateOf("50") }
    var showResize by remember { mutableStateOf(false) }
    var showTextEditor by remember { mutableStateOf(false) }
    var textDraft by remember { mutableStateOf("") }
    var fontDraft by remember { mutableStateOf("jameel") }
    var editingTextLayer by remember { mutableStateOf<Int?>(null) }
    var preview by remember { mutableStateOf(false) }
    var quantity by remember { mutableStateOf("1") }
    var printing by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var saveMessage by remember { mutableStateOf<String?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showImageEditor by remember { mutableStateOf(false) }
    var cropLeft by remember { mutableFloatStateOf(0f) }
    var cropTop by remember { mutableFloatStateOf(0f) }
    var cropRight by remember { mutableFloatStateOf(1f) }
    var cropBottom by remember { mutableFloatStateOf(1f) }
    var imageRotation by remember { mutableFloatStateOf(0f) }
    var showOpenDesign by remember { mutableStateOf(false) }
    var savedDesigns by remember { mutableStateOf<List<File>>(emptyList()) }
    var savedActionFile by remember { mutableStateOf<File?>(null) }
    var pendingSavedDelete by remember { mutableStateOf<File?>(null) }
    var showClearSavedConfirm by remember { mutableStateOf(false) }
    LaunchedEffect(initialDesignPath, initialImagePath) {
        try {
            if (!initialDesignPath.isNullOrBlank()) {
                val loaded = loadEditorDesign(context, File(initialDesignPath))
                layers.clear()
                layers.addAll(loaded.first)
                widthText = loaded.second.first.toString()
                heightText = loaded.second.second.toString()
                selectedLayer = 0
            } else if (!initialImagePath.isNullOrBlank()) {
                val bitmap = BitmapFactory.decodeFile(initialImagePath)
                if (bitmap != null) {
                    layers.clear()
                    layers.add(EditorLayer(bitmap))
                    selectedLayer = 0
                }
            }
        } catch (e: Exception) {
            status = e.message ?: "Could not open this recent design."
        }
    }
    LaunchedEffect(saveMessage) {
        if (saveMessage != null) {
            delay(1000)
            saveMessage = null
        }
    }
    val undoStack = remember { mutableStateListOf<List<EditorLayer>>() }
    val redoStack = remember { mutableStateListOf<List<EditorLayer>>() }
    fun rememberUndo() { undoStack.add(layers.toList()); if (undoStack.size > 30) undoStack.removeAt(0); redoStack.clear() }
    fun undoEdit() { if (undoStack.isNotEmpty()) { redoStack.add(layers.toList()); val old = undoStack.removeAt(undoStack.lastIndex); layers.clear(); layers.addAll(old); selectedLayer = selectedLayer.coerceIn(0, (layers.size - 1).coerceAtLeast(0)) } }
    fun redoEdit() { if (redoStack.isNotEmpty()) { undoStack.add(layers.toList()); val next = redoStack.removeAt(redoStack.lastIndex); layers.clear(); layers.addAll(next); selectedLayer = selectedLayer.coerceIn(0, (layers.size - 1).coerceAtLeast(0)) } }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    status = "Could not open this image. Please select another image."
                } else {
                    val sample = maxOf(1, Integer.highestOneBit(maxOf(bounds.outWidth, bounds.outHeight) / 2048))
                    val options = BitmapFactory.Options().apply { inSampleSize = sample }
                    val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                    if (bitmap != null) {
                        rememberUndo()
                        layers.add(EditorLayer(bitmap))
                        selectedLayer = layers.lastIndex
                        status = null
                    } else status = "Could not open this image. Please select another image."
                }
            } catch (e: Exception) { status = "Image could not be loaded: " + (e.message ?: "Unknown error") }
        }
    }

    val width = widthText.toIntOrNull()?.coerceIn(1, 54) ?: 50
    val height = heightText.toIntOrNull()?.coerceIn(1, 200) ?: 50
    val selected = layers.getOrNull(selectedLayer)
    val localDensity = androidx.compose.ui.platform.LocalDensity.current

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) { Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color(0xFF1765A8)) }
            Text("Editor", Modifier.weight(1f), fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1765A8))
            Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFF1F5FB)), border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFD8E2F0))) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { undoEdit() }, enabled = undoStack.isNotEmpty(), modifier = Modifier.size(38.dp)) { Icon(Icons.Default.Undo, "Undo", tint = if (undoStack.isNotEmpty()) Color(0xFF1765A8) else Color.LightGray) }
                    IconButton(onClick = { redoEdit() }, enabled = redoStack.isNotEmpty(), modifier = Modifier.size(38.dp)) { Icon(Icons.Default.Redo, "Redo", tint = if (redoStack.isNotEmpty()) Color(0xFF1765A8) else Color.LightGray) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(42.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { try { saveEditorDesign(context, layers.toList(), width, height); status = null; saveMessage = "Design Saved" } catch (e: Exception) { status = e.message ?: "Save failed." } }, modifier = Modifier.weight(1f).height(36.dp), contentPadding = PaddingValues(4.dp), shape = RoundedCornerShape(10.dp)) {
                Icon(Icons.Default.Save, null, modifier = Modifier.size(16.dp), tint = Color(0xFF1765A8)); Spacer(Modifier.width(4.dp)); Text("Save", fontSize = 12.sp)
            }
            OutlinedButton(onClick = { savedDesigns = File(context.filesDir, "editor_designs").listFiles()?.filter { it.extension == "json" }?.sortedByDescending { it.lastModified() } ?: emptyList(); showOpenDesign = true }, modifier = Modifier.weight(1f).height(36.dp), contentPadding = PaddingValues(4.dp), shape = RoundedCornerShape(10.dp)) {
                Icon(Icons.Default.FolderOpen, null, modifier = Modifier.size(16.dp), tint = Color(0xFF1765A8)); Spacer(Modifier.width(4.dp)); Text("Saved Folder", fontSize = 12.sp)
            }
            OutlinedButton(onClick = { showResize = true }, modifier = Modifier.weight(1f).height(36.dp), contentPadding = PaddingValues(4.dp), shape = RoundedCornerShape(10.dp)) {
                Icon(Icons.Default.Edit, null, modifier = Modifier.size(16.dp), tint = Color(0xFF1765A8)); Spacer(Modifier.width(4.dp)); Text("Size", fontSize = 12.sp)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(30 to 19, 38 to 28, 50 to 50).forEach { preset ->
                val active = width == preset.first && height == preset.second
                OutlinedButton(
                    onClick = { widthText = preset.first.toString(); heightText = preset.second.toString(); status = null },
                    modifier = Modifier.weight(1f).height(36.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
                    shape = RoundedCornerShape(9.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (active) Color(0xFFEAF2FF) else Color.White,
                        contentColor = if (active) Color(0xFF1765E8) else Color(0xFF526174)
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, if (active) Color(0xFF1765E8) else Color(0xFFD5DDE8))
                ) {
                    Icon(Icons.Default.FolderOpen, null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("${preset.first}×${preset.second}", fontSize = 11.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
        Text(width.toString() + " × " + height + " mm", Modifier.fillMaxWidth().height(19.dp), textAlign = TextAlign.Center, color = Color.Gray, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)

        // The sticker preview occupies a stable, independent area. Adding controls or images
        // never changes the preview's alignment or causes the sticker frame to jump.
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().background(Color(0xFFBFC0C4)), contentAlignment = Alignment.Center) {
            // Use the exact same rounded 203-DPI pixel dimensions as the print bitmap.
            // This keeps the on-screen sticker boundary and the exported print area identical.
            val printPixelWidth = stickerMillimetersToPixels(width)
            val printPixelHeight = stickerMillimetersToPixels(height)
            val ratio = printPixelWidth.toFloat() / printPixelHeight.toFloat().coerceAtLeast(1f)
            val frameWidth = minOf(maxWidth, maxHeight * ratio)
            val frameHeight = minOf(maxHeight, frameWidth / ratio)
            // Rounded sticker corners: clip the canvas contents and draw the
            // normal/warning border along the same rounded outline.
            val stickerCornerShape = RoundedCornerShape(9.dp)
            BoxWithConstraints(
                Modifier.size(frameWidth, frameHeight)
                    .clip(stickerCornerShape)
                    .background(Color.White)
            ) {
                val canvasWidth = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val canvasHeight = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                val editorCanvasBitmap = remember(layers.toList(), width, height) {
                    renderEditorBitmap(context, layers.toList(), width, height)
                }
                DisposableEffect(editorCanvasBitmap) {
                    onDispose { if (!editorCanvasBitmap.isRecycled) editorCanvasBitmap.recycle() }
                }
                Image(
                    bitmap = editorCanvasBitmap.asImageBitmap(),
                    contentDescription = "Sticker canvas",
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize()
                )
                val hasOverflow = layers.any {
                    isLayerOutsideSticker(context, it, canvasWidth, canvasHeight, localDensity.density, localDensity.fontScale)
                }
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val insetX = size.width * 0.045f
                    val insetY = size.height * 0.07f
                    drawRoundRect(
                        color = if (hasOverflow) Color(0xFFE53935) else Color(0xFFB8B8B8),
                        topLeft = androidx.compose.ui.geometry.Offset(insetX, insetY),
                        size = androidx.compose.ui.geometry.Size(size.width - insetX * 2f, size.height - insetY * 2f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                            width = 1.5.dp.toPx(),
                            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))
                        )
                    )
                }
                if (selectedLayer in layers.indices) {
                    Box(
                        Modifier.fillMaxSize().pointerInput(selectedLayer, layers.size) {
                            var recordedGesture = false
                            detectTransformGestures { _, pan, zoomChange, rotationChange ->
                                if (!recordedGesture) { rememberUndo(); recordedGesture = true }
                                val current = layers.getOrNull(selectedLayer) ?: return@detectTransformGestures
                                val nextX = (current.x + (pan.x / canvasWidth) * 0.5f).coerceIn(-0.5f, 0.5f)
                                val nextY = (current.y + (pan.y / canvasHeight) * 0.5f).coerceIn(-0.5f, 0.5f)
                                layers[selectedLayer] = current.copy(
                                    x = nextX,
                                    y = nextY,
                                    zoom = (current.zoom * zoomChange).coerceIn(0.25f, 4f),
                                    rotation = (current.rotation + rotationChange).coerceIn(-180f, 180f)
                                )
                            }
                        }
                    )
                }
            }
        }

        if (layers.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().height(38.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Layers:", color = Color.Gray, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(6.dp))
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    layers.forEachIndexed { index, _ ->
                        FilterChip(
                            selected = selectedLayer == index,
                            onClick = { selectedLayer = index },
                            label = { Text((if (layers[index].text == null) "Image " else "Text ") + (layers.take(index + 1).count { (it.text == null) == (layers[index].text == null) }), fontSize = 11.sp) },
                            modifier = Modifier.height(32.dp)
                        )
                    }
                }
            }
        } else {
            Spacer(Modifier.height(38.dp))
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { gallery.launch("image/*") },
                modifier = Modifier.weight(1f).height(40.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
                shape = RoundedCornerShape(11.dp)
            ) {
                Icon(Icons.Default.Collections, null, modifier = Modifier.size(18.dp), tint = Color(0xFF1765A8))
                Spacer(Modifier.width(6.dp))
                Text("Image", fontSize = 13.sp, color = Color(0xFF1765A8))
            }
            OutlinedButton(
                onClick = {
                    textDraft = ""
                    fontDraft = "jameel"
                    editingTextLayer = null
                    showTextEditor = true
                },
                modifier = Modifier.weight(1f).height(40.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
                shape = RoundedCornerShape(11.dp)
            ) { Icon(Icons.Default.Edit, null, modifier = Modifier.size(18.dp), tint = Color(0xFF1765A8)); Spacer(Modifier.width(6.dp)); Text("Add Text", fontSize = 13.sp, color = Color(0xFF1765A8)) }
        }

        if (selected != null) {
            Card(
                Modifier.fillMaxWidth().padding(top = 5.dp),
                shape = RoundedCornerShape(13.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF4F7FC))
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        Text("Position", fontSize = 11.sp, color = Color.Gray, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(8.dp))
                        Surface(shape = RoundedCornerShape(11.dp), color = Color.White, border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFD8E2F0))) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 3.dp)) {
                                IconButton(onClick = { layers[selectedLayer] = selected.copy(y = (selected.y - 0.04f).coerceAtLeast(-1.5f)) }, modifier = Modifier.size(34.dp)) { Icon(Icons.Default.ArrowUpward, "Move up", tint = Color(0xFF1765E8), modifier = Modifier.size(19.dp)) }
                                IconButton(onClick = { layers[selectedLayer] = selected.copy(x = (selected.x - 0.04f).coerceAtLeast(-1.5f)) }, modifier = Modifier.size(34.dp)) { Icon(Icons.Default.ArrowBack, "Move left", tint = Color(0xFF1765E8), modifier = Modifier.size(19.dp)) }
                                IconButton(onClick = { layers[selectedLayer] = selected.copy(x = (selected.x + 0.04f).coerceAtMost(1.5f)) }, modifier = Modifier.size(34.dp)) { Icon(Icons.Default.ArrowForward, "Move right", tint = Color(0xFF1765E8), modifier = Modifier.size(19.dp)) }
                                IconButton(onClick = { layers[selectedLayer] = selected.copy(y = (selected.y + 0.04f).coerceAtMost(1.5f)) }, modifier = Modifier.size(34.dp)) { Icon(Icons.Default.ArrowDownward, "Move down", tint = Color(0xFF1765E8), modifier = Modifier.size(19.dp)) }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        IconButton(onClick = { layers[selectedLayer] = selected.copy(zoom = (selected.zoom - 0.1f).coerceAtLeast(0.25f)) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.ZoomOut, "Zoom out", tint = Color(0xFF1765E8), modifier = Modifier.size(20.dp))
                        }
                        Slider(value = selected.zoom, onValueChange = { layers[selectedLayer] = selected.copy(zoom = it) }, valueRange = 0.25f..3f, modifier = Modifier.width(160.dp))
                        IconButton(onClick = { layers[selectedLayer] = selected.copy(zoom = (selected.zoom + 0.1f).coerceAtMost(3f)) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.ZoomIn, "Zoom in", tint = Color(0xFF1765E8), modifier = Modifier.size(20.dp))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (selected.text == null) {
                            OutlinedButton(
                                onClick = {
                                    cropLeft = 0f
                                    cropTop = 0f
                                    cropRight = 1f
                                    cropBottom = 1f
                                    imageRotation = selected.rotation
                                    showImageEditor = true
                                },
                                enabled = true,
                                modifier = Modifier.weight(1f).height(34.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                            ) { Icon(Icons.Default.Edit, null, modifier = Modifier.size(14.dp)); Text("Edit", fontSize = 11.sp) }
                        } else {
                            OutlinedButton(
                                onClick = { textDraft = selected.text ?: ""; fontDraft = selected.fontKey; editingTextLayer = selectedLayer; showTextEditor = true },
                                modifier = Modifier.weight(1f).height(34.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                            ) { Text("Edit Text", fontSize = 11.sp) }
                        }
                        OutlinedButton(
                            onClick = {
                                rememberUndo()
                                if (selectedLayer < layers.lastIndex) {
                                    val item = layers.removeAt(selectedLayer)
                                    layers.add(selectedLayer + 1, item)
                                    selectedLayer += 1
                                }
                            },
                            enabled = selectedLayer < layers.lastIndex,
                            modifier = Modifier.weight(1f).height(34.dp),
                            contentPadding = PaddingValues(horizontal = 3.dp, vertical = 0.dp)
                        ) { Icon(Icons.Default.ArrowUpward, null, modifier = Modifier.size(15.dp)); Text("Forward", fontSize = 11.sp) }
                        OutlinedButton(
                            onClick = {
                                rememberUndo()
                                if (selectedLayer > 0) {
                                    val item = layers.removeAt(selectedLayer)
                                    layers.add(selectedLayer - 1, item)
                                    selectedLayer -= 1
                                }
                            },
                            enabled = selectedLayer > 0,
                            modifier = Modifier.weight(1f).height(34.dp),
                            contentPadding = PaddingValues(horizontal = 3.dp, vertical = 0.dp)
                        ) { Icon(Icons.Default.ArrowDownward, null, modifier = Modifier.size(15.dp)); Text("Backward", fontSize = 11.sp) }
                        OutlinedButton(
                            onClick = {
                                rememberUndo()
                                layers.removeAt(selectedLayer)
                                selectedLayer = (selectedLayer - 1).coerceAtLeast(0)
                            },
                            modifier = Modifier.weight(1f).height(34.dp),
                            contentPadding = PaddingValues(horizontal = 3.dp, vertical = 0.dp)
                        ) { Icon(Icons.Default.Delete, null, modifier = Modifier.size(15.dp)); Text("Remove", fontSize = 11.sp) }
                    }
                }
            }
        } else {
            Spacer(Modifier.height(5.dp))
        }

        saveMessage?.let { message ->
            Popup(alignment = Alignment.TopCenter, onDismissRequest = {}) {
                Surface(
                    modifier = Modifier.padding(top = 12.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFEAF2FF),
                    shadowElevation = 6.dp
                ) {
                    Text(
                        message,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        color = Color(0xFF1765A8),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        Button(
            onClick = {
                if (layers.isEmpty()) status = "Please add an image or text first."
                else try {
                    previewBitmap = renderEditorBitmap(context, layers.toList(), width, height)
                    quantity = "1"
                    preview = true
                    status = null
                } catch (e: Exception) { status = e.message ?: "Could not prepare preview." }
            },
            enabled = layers.isNotEmpty() && !printing,
            modifier = Modifier.fillMaxWidth().padding(top = 5.dp).height(44.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1765A8))
        ) { Icon(Icons.Default.Print, null, modifier = Modifier.size(19.dp)); Spacer(Modifier.width(7.dp)); Text("Print / Preview", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
    }

    if (showTextEditor) {
        AlertDialog(
            onDismissRequest = { showTextEditor = false },
            containerColor = Color(0xFFEAF5FF),
            titleContentColor = Color(0xFF1765A8),
            textContentColor = Color(0xFF243B53),
            iconContentColor = Color(0xFF1765A8),
            title = { Text("Add / Edit Text", fontWeight = FontWeight.Bold) },
            text = {
                // Keep the typing field in its own vertical area. Without an explicit
                // Column container, the field and formatting controls can crowd/overlap
                // in the dialog, making editor controls appear inside the text box.
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = textDraft,
                        onValueChange = { textDraft = it },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 140.dp),
                        label = { Text("Sticker text") },
                        placeholder = { Text("Enter your text") },
                        singleLine = false,
                        maxLines = 5
                    )
                    Text("Selected font preview", color = Color(0xFF1765A8), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    AndroidView(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 34.dp, max = 70.dp)
                            .background(Color.White, RoundedCornerShape(8.dp)).padding(6.dp),
                        factory = { android.widget.TextView(it).apply {
                            textSize = 18f
                            setTextColor(android.graphics.Color.BLACK)
                            gravity = android.view.Gravity.CENTER_VERTICAL
                        } },
                        update = {
                            it.text = textDraft.ifBlank { "Your text will look like this" }
                            it.typeface = editorTypeface(context, fontDraft, false)
                        }
                    )
                    Text("Urdu Fonts", fontWeight = FontWeight.SemiBold, color = Color(0xFF1765A8), fontSize = 12.sp)
                    val urduFonts = listOf(
                        "noto_nastaliq" to "نوٹو نستعلیق اردو",
                        "noto_naskh" to "نوٹو نسخ"
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        urduFonts.forEach { (key, name) ->
                            FilterChip(selected = fontDraft == key, onClick = { fontDraft = key },
                                label = {
                                    AndroidView(
                                        modifier = Modifier.fillMaxWidth(),
                                        factory = { android.widget.TextView(it).apply {
                                            textSize = 10f
                                            setTextColor(android.graphics.Color.rgb(23, 101, 168))
                                            gravity = android.view.Gravity.CENTER
                                        } },
                                        update = {
                                            it.text = name
                                            it.typeface = editorTypeface(context, key, false)
                                        }
                                    )
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 42.dp))
                        }
                    }
                    Text("English Fonts", fontWeight = FontWeight.SemiBold, color = Color(0xFF1765A8), fontSize = 12.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("roboto" to "Roboto", "serif" to "Serif").forEach { (key, name) ->
                            FilterChip(selected = fontDraft == key, onClick = { fontDraft = key },
                                label = {
                                    AndroidView(
                                        modifier = Modifier.fillMaxWidth(),
                                        factory = { android.widget.TextView(it).apply {
                                            textSize = 10f
                                            setTextColor(android.graphics.Color.rgb(23, 101, 168))
                                            gravity = android.view.Gravity.CENTER
                                        } },
                                        update = {
                                            it.text = name
                                            it.typeface = editorTypeface(context, key, false)
                                        }
                                    )
                                }, modifier = Modifier.weight(1f).heightIn(min = 42.dp))
                        }
                    }
                    val ti = editingTextLayer
                    val tl = ti?.let { layers.getOrNull(it)?.takeIf { layer -> layer.text != null } }
                    if (tl != null && ti != null) {
                        Text("Font size", fontWeight = FontWeight.SemiBold, color = Color(0xFF1765A8))
                        Slider(value = tl.fontSize, onValueChange = { layers[ti] = tl.copy(fontSize = it) }, valueRange = 10f..100f)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = tl.bold, onCheckedChange = { layers[ti] = tl.copy(bold = it) })
                            Text("Bold")
                            TextButton(onClick = { layers[ti] = tl.copy(textAlign = 0) }) { Text("Left") }
                            TextButton(onClick = { layers[ti] = tl.copy(textAlign = 1) }) { Text("Center") }
                            TextButton(onClick = { layers[ti] = tl.copy(textAlign = 2) }) { Text("Right") }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (textDraft.isNotBlank()) {
                            rememberUndo()
                            val editIndex = editingTextLayer
                            if (editIndex != null && editIndex in layers.indices && layers[editIndex].text != null) {
                                layers[editIndex] = layers[editIndex].copy(text = textDraft, fontKey = fontDraft)
                                selectedLayer = editIndex
                            } else {
                                val blank = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                                layers.add(EditorLayer(bitmap = blank, text = textDraft, fontKey = fontDraft))
                                selectedLayer = layers.lastIndex
                            }
                        }
                        showTextEditor = false
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1765A8), contentColor = Color.White)
                ) { Text("Apply") }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showTextEditor = false },
                    shape = RoundedCornerShape(10.dp),                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = Color(0xFF1765A8)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFB7D8F3))
                ) { Text("Cancel") }
            }
        )
    }

    if (showImageEditor && selected != null && selected.text == null) {
        Dialog(
            onDismissRequest = { showImageEditor = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color(0xFFEAF5FF)
            ) {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier.fillMaxWidth().height(60.dp).background(Color(0xFFEAF5FF)).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showImageEditor = false },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = Color(0xFF1765A8)),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFB7D8F3))
                        ) { Text("Cancel", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                        Spacer(Modifier.weight(1f))
                        Text("Image Editor", color = Color(0xFF1765A8), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        OutlinedButton(
                            onClick = {
                                imageRotation = (imageRotation + 90f) % 360f
                                cropLeft = 0f; cropTop = 0f; cropRight = 1f; cropBottom = 1f
                            },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = Color(0xFF1765A8)),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFB7D8F3))
                        ) { Text("Rotation", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                        Button(
                            onClick = {
                                rememberUndo()
                                val source = selected.bitmap
                                val matrix = android.graphics.Matrix().apply { postRotate(imageRotation) }
                                val rotated = if (imageRotation % 360f == 0f) source else Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
                                val left = (rotated.width * cropLeft).toInt().coerceIn(0, rotated.width - 1)
                                val top = (rotated.height * cropTop).toInt().coerceIn(0, rotated.height - 1)
                                val right = (rotated.width * cropRight).toInt().coerceIn(left + 1, rotated.width)
                                val bottom = (rotated.height * cropBottom).toInt().coerceIn(top + 1, rotated.height)
                                val cropped = if (left == 0 && top == 0 && right == rotated.width && bottom == rotated.height) rotated
                                    else Bitmap.createBitmap(rotated, left, top, right - left, bottom - top)
                                layers[selectedLayer] = selected.copy(bitmap = cropped, rotation = 0f)
                                showImageEditor = false
                            },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 13.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1765A8), contentColor = Color.White)
                        ) { Text("Apply", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    }
                    Box(
                        Modifier.fillMaxWidth().weight(1f).padding(horizontal = 10.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        BoxWithConstraints(
                            Modifier.fillMaxWidth().heightIn(max = 430.dp).aspectRatio(
                                (selected.bitmap.width.toFloat() / selected.bitmap.height.toFloat()).coerceIn(0.45f, 2.2f)
                            ).background(Color.White),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = selected.bitmap.asImageBitmap(),
                                contentDescription = "Image crop preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().graphicsLayer { rotationZ = imageRotation }
                            )
                            androidx.compose.foundation.Canvas(
                                Modifier.fillMaxSize().pointerInput(selectedLayer, selected.bitmap.width, selected.bitmap.height) {
                                    var dragMode = 0
                                    detectDragGestures(
                                        onDragStart = { p ->
                                            val l = size.width * cropLeft
                                            val t = size.height * cropTop
                                            val r = size.width * cropRight
                                            val b = size.height * cropBottom
                                            val hit = 56.dp.toPx()
                                            val handles = listOf(
                                                Triple(1, l, t), Triple(2, r, t),
                                                Triple(3, l, b), Triple(4, r, b)
                                            )
                                            val nearest = handles.minByOrNull { (_, x, y) ->
                                                kotlin.math.hypot(p.x - x, p.y - y)
                                            }
                                            dragMode = when {
                                                nearest != null && kotlin.math.hypot(p.x - nearest.second, p.y - nearest.third) <= hit -> nearest.first
                                                p.x in l..r && p.y in t..b -> 5
                                                else -> 0
                                            }
                                        },
                                        onDrag = { change, drag ->
                                            change.consume()
                                            val dx = drag.x / size.width.coerceAtLeast(1).toFloat()
                                            val dy = drag.y / size.height.coerceAtLeast(1).toFloat()
                                            when (dragMode) {
                                                1 -> { cropLeft = (cropLeft + dx).coerceIn(0f, cropRight - 0.05f); cropTop = (cropTop + dy).coerceIn(0f, cropBottom - 0.05f) }
                                                2 -> { cropRight = (cropRight + dx).coerceIn(cropLeft + 0.05f, 1f); cropTop = (cropTop + dy).coerceIn(0f, cropBottom - 0.05f) }
                                                3 -> { cropLeft = (cropLeft + dx).coerceIn(0f, cropRight - 0.05f); cropBottom = (cropBottom + dy).coerceIn(cropTop + 0.05f, 1f) }
                                                4 -> { cropRight = (cropRight + dx).coerceIn(cropLeft + 0.05f, 1f); cropBottom = (cropBottom + dy).coerceIn(cropTop + 0.05f, 1f) }
                                                5 -> {
                                                    val w = cropRight - cropLeft; val h = cropBottom - cropTop
                                                    val nl = (cropLeft + dx).coerceIn(0f, 1f - w)
                                                    val nt = (cropTop + dy).coerceIn(0f, 1f - h)
                                                    cropLeft = nl; cropRight = nl + w; cropTop = nt; cropBottom = nt + h
                                                }
                                                else -> Unit
                                            }
                                        },
                                        onDragEnd = { dragMode = 0 },
                                        onDragCancel = { dragMode = 0 }
                                    )
                                }
                            ) {
                                val l = size.width * cropLeft
                                val t = size.height * cropTop
                                val r = size.width * cropRight
                                val b = size.height * cropBottom
                                val shade = Color(0x990B2E4F)
                                drawRect(shade, androidx.compose.ui.geometry.Offset.Zero, androidx.compose.ui.geometry.Size(size.width, t))
                                drawRect(shade, androidx.compose.ui.geometry.Offset(0f, b), androidx.compose.ui.geometry.Size(size.width, size.height-b))
                                drawRect(shade, androidx.compose.ui.geometry.Offset(0f, t), androidx.compose.ui.geometry.Size(l, b-t))
                                drawRect(shade, androidx.compose.ui.geometry.Offset(r, t), androidx.compose.ui.geometry.Size(size.width-r, b-t))
                                drawRoundRect(Color(0xFF1765A8), androidx.compose.ui.geometry.Offset(l,t), androidx.compose.ui.geometry.Size(r-l,b-t), cornerRadius = androidx.compose.ui.geometry.CornerRadius(5.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(2.5.dp.toPx()))
                                for (i in 1..2) {
                                    val x = l + (r-l)*i/3f
                                    val y = t + (b-t)*i/3f
                                    drawLine(Color(0x99FFFFFF), androidx.compose.ui.geometry.Offset(x,t), androidx.compose.ui.geometry.Offset(x,b), 1.dp.toPx())
                                    drawLine(Color(0x99FFFFFF), androidx.compose.ui.geometry.Offset(l,y), androidx.compose.ui.geometry.Offset(r,y), 1.dp.toPx())
                                }
                                val handle = 16.dp.toPx()
                                listOf(
                                    androidx.compose.ui.geometry.Offset(l,t),
                                    androidx.compose.ui.geometry.Offset(r,t),
                                    androidx.compose.ui.geometry.Offset(l,b),
                                    androidx.compose.ui.geometry.Offset(r,b)
                                ).forEach { p ->
                                    drawCircle(Color(0xFF1765A8), handle/2f, p)
                                    drawCircle(Color.White, handle/2f, p, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (showOpenDesign) {
        AlertDialog(
            onDismissRequest = { showOpenDesign = false },
            title = { Text("Saved Designs", color = Color(0xFF1765A8), fontWeight = FontWeight.Bold) },
            containerColor = Color(0xFFEAF5FF),
            titleContentColor = Color(0xFF1765A8),
            textContentColor = Color(0xFF243B53),
            iconContentColor = Color(0xFF1765A8),
            text = {
                Column(Modifier.heightIn(max = 390.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showClearSavedConfirm = true }, enabled = savedDesigns.isNotEmpty()) {
                            Icon(Icons.Default.Delete, null, tint = Color(0xFF1765A8))
                            Spacer(Modifier.width(4.dp))
                            Text("Clear All", color = Color(0xFF1765A8))
                        }
                    }
                    if (savedDesigns.isEmpty()) Text("No saved designs yet.")
                    savedDesigns.forEachIndexed { index, file ->
                        val designData = remember(file) { runCatching { loadEditorDesign(context, file) }.getOrNull() }
                        val thumbnail = remember(designData) {
                            designData?.let { runCatching { renderEditorBitmap(context, it.first, it.second.first, it.second.second) }.getOrNull() }
                        }
                        DisposableEffect(thumbnail) {
                            onDispose { thumbnail?.let { if (!it.isRecycled) it.recycle() } }
                        }
                        OutlinedButton(
                            onClick = {
                                try {
                                    val loaded = designData ?: loadEditorDesign(context, file)
                                    layers.clear(); layers.addAll(loaded.first)
                                    widthText = loaded.second.first.toString(); heightText = loaded.second.second.toString()
                                    selectedLayer = 0; showOpenDesign = false; status = "Design opened."
                                } catch (e: Exception) { status = e.message ?: "Could not open design." }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 82.dp).pointerInput(file) {
                                detectTapGestures(onLongPress = { savedActionFile = file })
                            },
                            contentPadding = PaddingValues(8.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = Color(0xFF1765A8)),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFB7D8F3))
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (thumbnail != null) {
                                    Image(thumbnail.asImageBitmap(), null, Modifier.size(64.dp), contentScale = ContentScale.Fit)
                                } else {
                                    Box(Modifier.size(64.dp).background(Color(0xFFEAF2FF), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Collections, null, tint = Color(0xFF1765A8))
                                    }
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Design " + (index + 1), fontWeight = FontWeight.Bold, color = Color(0xFF1765A8))
                                    Text(
                                        designData?.let { it.second.first.toString() + " × " + it.second.second + " mm • " + it.first.size + " items" } ?: file.nameWithoutExtension,
                                        fontSize = 11.sp,
                                        color = Color(0xFF526174)
                                    )
                                    Text("Tap to open", fontSize = 10.sp, color = Color.Gray)
                                }
                            }
                        }
                        if (savedActionFile == file) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = {
                                    try {
                                        val loaded = designData ?: loadEditorDesign(context, file)
                                        layers.clear(); layers.addAll(loaded.first)
                                        widthText = loaded.second.first.toString(); heightText = loaded.second.second.toString()
                                        selectedLayer = 0; showOpenDesign = false; savedActionFile = null
                                    } catch (e: Exception) { status = e.message ?: "Could not edit design." }
                                }) { Icon(Icons.Default.Edit, null); Spacer(Modifier.width(4.dp)); Text("Edit", color = Color(0xFF1765A8)) }
                                TextButton(onClick = { pendingSavedDelete = file; savedActionFile = null }) {
                                    Icon(Icons.Default.Delete, null, tint = Color(0xFFB42318)); Spacer(Modifier.width(4.dp)); Text("Delete", color = Color(0xFFB42318))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                OutlinedButton(
                    onClick = { showOpenDesign = false },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = Color(0xFF1765A8)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFB7D8F3))
                ) { Text("Close") }
            }
        )
    }
    pendingSavedDelete?.let { file ->
        AlertDialog(
            onDismissRequest = { pendingSavedDelete = null },
            containerColor = Color(0xFFEAF5FF),
            titleContentColor = Color(0xFF1765A8),
            textContentColor = Color(0xFF243B53),
            shape = RoundedCornerShape(20.dp),
            title = { Text("Delete saved design?", fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to delete this saved design?") },
            confirmButton = {
                Button(onClick = {
                    file.delete()
                    savedDesigns = File(context.filesDir, "editor_designs").listFiles()?.filter { it.extension == "json" }?.sortedByDescending { it.lastModified() } ?: emptyList()
                    pendingSavedDelete = null
                }, shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1765A8))) { Text("Yes") }
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingSavedDelete = null }, shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = Color(0xFF1765A8))) { Text("No") }
            }
        )
    }
    if (showClearSavedConfirm) {
        AlertDialog(
            onDismissRequest = { showClearSavedConfirm = false },
            containerColor = Color(0xFFEAF5FF),
            titleContentColor = Color(0xFF1765A8),
            textContentColor = Color(0xFF243B53),
            shape = RoundedCornerShape(20.dp),
            title = { Text("Clear Saved Designs?", fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to delete all saved designs?") },
            confirmButton = {
                Button(onClick = {
                    savedDesigns.forEach { it.delete() }
                    savedDesigns = emptyList()
                    showClearSavedConfirm = false
                }, shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1765A8))) { Text("Yes") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showClearSavedConfirm = false }, shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = Color(0xFF1765A8))) { Text("No") }
            }
        )
    }

    if (showResize) {
        AlertDialog(
            onDismissRequest = { showResize = false },
            title = { Text("Sticker Size (mm)", color = Color(0xFF1765A8), fontWeight = FontWeight.Bold) },
            containerColor = Color(0xFFEAF5FF),
            titleContentColor = Color(0xFF1765A8),
            textContentColor = Color(0xFF243B53),
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(widthText, { widthText = it.filter(Char::isDigit).take(3) }, label = { Text("Width (mm)") }, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    OutlinedTextField(heightText, { heightText = it.filter(Char::isDigit).take(3) }, label = { Text("Height (mm)") }, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val w = widthText.toIntOrNull(); val h = heightText.toIntOrNull()
                        if (w != null && h != null && w in 1..54 && h in 1..200) {
                            widthText = w.toString(); heightText = h.toString(); showResize = false; status = null
                        } else status = "Width must be 1–54 mm and height 1–200 mm."
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1765A8), contentColor = Color.White)
                ) { Text("Apply") }
            },
            dismissButton = {                OutlinedButton(
                    onClick = { showResize = false },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = Color(0xFF1765A8)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFB7D8F3))
                ) { Text("Cancel") }
            }
        )
    }

    if (preview && previewBitmap != null) {
        Dialog(onDismissRequest = { if (!printing) { preview = false; previewBitmap?.recycle(); previewBitmap = null } }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                shape = RoundedCornerShape(26.dp),
                color = Color.White,
                shadowElevation = 12.dp
            ) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Print Label", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF17233D))
                            Text("Review your label before printing", fontSize = 12.sp, color = Color.Gray)
                        }
                        Button(
                            enabled = !printing,
                            onClick = { preview = false; previewBitmap?.recycle(); previewBitmap = null },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)
                        ) { Text("Close") }
                    }
                    Card(
                        Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF3F6FB))
                    ) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("PRINT PREVIEW", fontSize = 10.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                            Box(Modifier.fillMaxWidth().heightIn(max = 250.dp), contentAlignment = Alignment.Center) {
                                Image(previewBitmap!!.asImageBitmap(), null, modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp), contentScale = ContentScale.Fit)
                            }
                            Text(width.toString() + " × " + height + " mm", color = Color.Gray, fontSize = 12.sp)
                        }
                    }
                    Text("Number of copies", fontWeight = FontWeight.SemiBold, color = Color(0xFF17233D))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        OutlinedButton(
                            onClick = { quantity = ((quantity.toIntOrNull() ?: 0) - 1).coerceAtLeast(1).toString() },
                            enabled = !printing && (quantity.toIntOrNull() ?: 0) > 1,
                            modifier = Modifier.height(54.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) { Icon(Icons.Default.Remove, contentDescription = "Decrease copies") }
                        OutlinedTextField(
                            value = quantity,
                            onValueChange = { quantity = it.filter(Char::isDigit).take(3) },
                            modifier = Modifier.width(116.dp).height(64.dp).padding(horizontal = 6.dp),
                            singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = Color(0xFF1765A8)),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number),
                            enabled = !printing
                        )
                        OutlinedButton(
                            onClick = { quantity = ((quantity.toIntOrNull() ?: 0) + 1).coerceAtMost(999).toString() },
                            enabled = !printing && (quantity.toIntOrNull() ?: 0) < 999,
                            modifier = Modifier.height(54.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) { Icon(Icons.Default.Add, contentDescription = "Increase copies") }
                    }
                    Button(
                        onClick = {
                            val copies = quantity.toIntOrNull()?.coerceIn(1, 999) ?: 1
                            printing = true
                            val image = previewBitmap!!
                            val designFile = saveEditorDesign(context, layers.toList(), width, height)
                            saveEditorRecent(context, image, width, height, designFile)
                            Thread {
                                try {
                                    val result = LabelsPrinterManager.printCustomBitmap(context, image, width, height, copies)
                                    context.mainExecutor.execute {
                                        printing = false; status = "Print Successfully"
                                    }
                                } catch (e: Exception) {
                                    context.mainExecutor.execute {
                                        printing = false
                                        val message = e.message.orEmpty()
                                        status = when {
                                            message.contains("bluetooth", true) || message.contains("reconnect", true) || message.contains("paired printer", true) -> "Bluetooth Connection Not Available"
                                            message.contains("printer", true) || message.contains("connection", true) -> "Printer Not Available"
                                            else -> "Print Failed"
                                        }
                                    }
                                }
                            }.start()
                        },
                        enabled = !printing,
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                        shape = RoundedCornerShape(15.dp)
                    ) { Text(if (printing) "Sending to printer..." else "Print", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                    status?.let { message ->
                        Text(message, Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            color = if (message == "Print Successfully") Color(0xFF15803D) else Color(0xFFDC2626))
                    }
                }
            }
        }
    }
}


private fun editorTypeface(context: android.content.Context, fontKey: String, bold: Boolean): android.graphics.Typeface {
    val style = if (bold) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL
    val base = when (fontKey) {
        "jameel", "noto_nastaliq" -> try { android.graphics.Typeface.createFromAsset(context.assets, "fonts/noto_nastaliq_urdu.ttf") }
            catch (_: Exception) { android.graphics.Typeface.create("serif", style) }
        "noto_naskh" -> try { android.graphics.Typeface.createFromAsset(context.assets, "fonts/noto_naskh_arabic.ttf") }
            catch (_: Exception) { android.graphics.Typeface.create("serif", style) }
        "roboto", "sans_serif" -> android.graphics.Typeface.create("sans-serif", style)
        "serif" -> android.graphics.Typeface.create("serif", style)
        else -> android.graphics.Typeface.DEFAULT
    }
    return android.graphics.Typeface.create(base, style)
}

private fun isLayerOutsideSticker(context: android.content.Context, layer: EditorLayer, canvasWidth: Float, canvasHeight: Float, density: Float, fontScale: Float): Boolean {
    val cx = canvasWidth / 2f + layer.x * canvasWidth
    val cy = canvasHeight / 2f + layer.y * canvasHeight
    val bounds = if (layer.text != null) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            // Match renderEditorBitmap(): fontSize is already in 203-DPI bitmap pixels.
            textSize = layer.fontSize * layer.zoom
            typeface = editorTypeface(context, layer.fontKey, layer.bold)
        }
        val lines = layer.text.split("\n")
        val textWidth = (lines.maxOfOrNull { paint.measureText(it) } ?: 0f).coerceAtLeast(1f)
        val textHeight = (paint.fontMetrics.descent - paint.fontMetrics.ascent) * lines.size.coerceAtLeast(1)
        val left = when (layer.textAlign) { 0 -> cx; 2 -> cx - textWidth; else -> cx - textWidth / 2f }
        RectF(left, cy - textHeight / 2f, left + textWidth, cy + textHeight / 2f)
    } else {
        val fit = if (layer.crop) max(canvasWidth / layer.bitmap.width, canvasHeight / layer.bitmap.height)
            else min(canvasWidth / layer.bitmap.width, canvasHeight / layer.bitmap.height)
        val dw = layer.bitmap.width * fit * layer.zoom
        val dh = layer.bitmap.height * fit * layer.zoom
        val left = cx - dw / 2f
        val top = cy - dh / 2f
        val radians = Math.toRadians(layer.rotation.toDouble())
        val cos = kotlin.math.abs(kotlin.math.cos(radians)).toFloat()
        val sin = kotlin.math.abs(kotlin.math.sin(radians)).toFloat()
        val rotatedW = dw * cos + dh * sin
        val rotatedH = dw * sin + dh * cos
        RectF(cx - rotatedW / 2f, cy - rotatedH / 2f, cx + rotatedW / 2f, cy + rotatedH / 2f)
    }
    return bounds.left < 0f || bounds.top < 0f || bounds.right > canvasWidth || bounds.bottom > canvasHeight
}

private fun stickerMillimetersToPixels(sizeMm: Int): Int =
    (sizeMm / 25.4f * 203f).toInt().coerceAtLeast(1)

private fun renderEditorBitmap(context: android.content.Context, layers: List<EditorLayer>, widthMm: Int, heightMm: Int): Bitmap {
    val w = stickerMillimetersToPixels(widthMm)
    val h = stickerMillimetersToPixels(heightMm)
    val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(result); canvas.drawColor(AndroidColor.WHITE)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    layers.forEach { layer ->
                val save = canvas.save()
        canvas.clipRect(0f, 0f, w.toFloat(), h.toFloat())
        if (layer.text != null) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.BLACK
                textAlign = when (layer.textAlign) { 0 -> Paint.Align.LEFT; 2 -> Paint.Align.RIGHT; else -> Paint.Align.CENTER }
                textSize = layer.fontSize * layer.zoom
                typeface = editorTypeface(context, layer.fontKey, layer.bold)
            }
            val x = w / 2f + layer.x * w
            val centerY = h / 2f + layer.y * h
            val lines = layer.text.split("\n")
            val lineHeight = textPaint.descent() - textPaint.ascent()
            val totalHeight = lineHeight * lines.size.coerceAtLeast(1)
            val firstBaseline = centerY - totalHeight / 2f - textPaint.ascent()
            canvas.save()
            canvas.rotate(layer.rotation, x, centerY)
            lines.forEachIndexed { lineIndex, line ->
                canvas.drawText(line, x, firstBaseline + lineIndex * lineHeight, textPaint)
            }
            canvas.restore()
        } else {
            val b = layer.bitmap
            val fit = if (layer.crop) max(w.toFloat() / b.width, h.toFloat() / b.height) else min(w.toFloat() / b.width, h.toFloat() / b.height)
            val dw = b.width * fit * layer.zoom; val dh = b.height * fit * layer.zoom
            val left = (w - dw) / 2f + layer.x * w; val top = (h - dh) / 2f + layer.y * h
            canvas.save(); canvas.rotate(layer.rotation, left + dw / 2f, top + dh / 2f)
            canvas.drawBitmap(b, null, RectF(left, top, left + dw, top + dh), paint); canvas.restore()
        }
        canvas.restoreToCount(save)
    }
    return result
}

private fun saveEditorRecent(context: android.content.Context, bitmap: Bitmap, width: Int, height: Int, designFile: File) {
    try {
        val dir = File(context.filesDir, "editor_recent").apply { mkdirs() }
        val file = File(dir, "editor_" + System.currentTimeMillis() + ".png")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val editorPrefs = context.getSharedPreferences("labels_editor_recent", 0)
        val editorArray = org.json.JSONArray(editorPrefs.getString("items", "[]"))
        val editorEntries = mutableListOf<org.json.JSONObject>()
        editorEntries.add(org.json.JSONObject().apply {
            put("path", file.absolutePath); put("designPath", designFile.absolutePath)
            put("width", width); put("height", height); put("time", System.currentTimeMillis())
        })
        for (i in 0 until editorArray.length()) editorEntries.add(editorArray.getJSONObject(i))
        val autoPrefs = context.getSharedPreferences("labels_recent", 0)
        val autoArray = org.json.JSONArray(autoPrefs.getString("recent_history", "[]"))
        val combined = mutableListOf<Pair<Long, Pair<String, Int>>>()
        for (i in 0 until autoArray.length()) {
            combined.add(autoArray.getJSONObject(i).optLong("time", 0L) to ("automatic" to i))
        }
        for (i in editorEntries.indices) {
            combined.add(editorEntries[i].optLong("time", 0L) to ("editor" to i))
        }
        val keep = combined.sortedByDescending { it.first }.take(20)
        val keepAuto = keep.filter { it.second.first == "automatic" }.map { it.second.second }.toSet()
        val keepEditor = keep.filter { it.second.first == "editor" }.map { it.second.second }.toSet()
        val savedAuto = org.json.JSONArray()
        for (i in 0 until autoArray.length()) if (i in keepAuto) savedAuto.put(autoArray.getJSONObject(i))
        autoPrefs.edit().putString("recent_history", savedAuto.toString())
            .putBoolean("has_recent", savedAuto.length() > 0).apply()
        val savedEditor = org.json.JSONArray()
        for (i in editorEntries.indices) {
            val entry = editorEntries[i]
            if (i in keepEditor) savedEditor.put(entry)
            else if (i > 0) File(entry.optString("path")).delete()
        }
        editorPrefs.edit().putString("items", savedEditor.toString()).apply()
    } catch (_: Exception) { }
}

private fun saveEditorDesign(context: android.content.Context, layers: List<EditorLayer>, width: Int, height: Int): File {
    val dir = File(context.filesDir, "editor_designs").apply { mkdirs() }
    val id = "design_" + System.currentTimeMillis()
    val items = org.json.JSONArray()
    layers.forEachIndexed { index, layer ->
        val item = org.json.JSONObject().put("text", layer.text).put("x", layer.x).put("y", layer.y)
            .put("zoom", layer.zoom).put("crop", layer.crop).put("rotation", layer.rotation)
            .put("fontSize", layer.fontSize).put("bold", layer.bold).put("textAlign", layer.textAlign).put("fontKey", layer.fontKey)
        if (layer.text == null) {
            val imageFile = File(dir, "${id}_${index}.png")
            FileOutputStream(imageFile).use { layer.bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            item.put("image", imageFile.name)
        }
        items.put(item)
    }
    val designFile = File(dir, "$id.json")
    designFile.writeText(org.json.JSONObject().put("width", width).put("height", height).put("layers", items).toString())
    return designFile
}
private fun loadEditorDesign(context: android.content.Context, file: File): Pair<List<EditorLayer>, Pair<Int, Int>> {
    val json = org.json.JSONObject(file.readText())
    val items = json.getJSONArray("layers")
    val loaded = mutableListOf<EditorLayer>()
    for (i in 0 until items.length()) {
        val item = items.getJSONObject(i)
        val text = if (item.isNull("text")) null else item.getString("text")
        val bitmap = if (text == null) BitmapFactory.decodeFile(File(file.parentFile, item.getString("image")).absolutePath)
            ?: throw IllegalStateException("Image file missing.") else Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        loaded.add(EditorLayer(bitmap, text, item.optDouble("x", 0.0).toFloat(), item.optDouble("y", 0.0).toFloat(),
            item.optDouble("zoom", 1.0).toFloat(), item.optBoolean("crop", false), item.optDouble("rotation", 0.0).toFloat(),
            item.optDouble("fontSize", 32.0).toFloat(), item.optBoolean("bold", true), item.optInt("textAlign", 1), item.optString("fontKey", "noto_naskh")))
    }
    return loaded to (json.getInt("width") to json.getInt("height"))
}