package com.labels.app

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothAdapter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.bixolon.labelprinter.BixolonLabelPrinter

object LabelsPrinterManager {
    @Volatile private var printer: BixolonLabelPrinter? = null
    @Volatile var connectedName: String? = null
        private set

    fun isConnected(): Boolean = try { printer?.isConnected() == true } catch (_: Throwable) { false }

    private fun bluetoothAdapter(): BluetoothAdapter {
        return BluetoothAdapter.getDefaultAdapter()
            ?: throw IllegalStateException("Bluetooth is not available on this device")
    }

    fun findPaired(context: android.content.Context): List<BluetoothDevice> {
        if (Build.VERSION.SDK_INT >= 31 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) throw SecurityException("Bluetooth permission is required")
        val adapter = bluetoothAdapter()
        if (!adapter.isEnabled) throw IllegalStateException("Turn on Bluetooth")
        return adapter.bondedDevices?.toList()?.sortedBy { device ->
            try { device.name ?: device.address } catch (_: SecurityException) { device.address }
        } ?: emptyList()
    }

    fun reconnectSaved(context: android.content.Context): Boolean {
        if (Build.VERSION.SDK_INT >= 31 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) return false
        val address = context.getSharedPreferences("labels_printer", 0).getString("printer_address", null) ?: return false
        val device = findPaired(context).firstOrNull { it.address.equals(address, ignoreCase = true) } ?: return false
        return connect(context, device)
    }

    fun connect(context: android.content.Context, device: BluetoothDevice): Boolean {
        if (Build.VERSION.SDK_INT >= 31 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) throw SecurityException("Bluetooth permission is required")
        if (!bluetoothAdapter().isEnabled) throw IllegalStateException("Turn on Bluetooth")
        val sdk = try {
            // BIXOLON SDK uses its Handler/Looper message queue for connection events.
            BixolonLabelPrinter(
                context.applicationContext,
                Handler(Looper.getMainLooper()),
                null
            )
        } catch (error: Throwable) {
            throw IllegalStateException(
                "BIXOLON SDK could not start: ${error.message ?: error.javaClass.simpleName}. Check the SDK JAR and required native libraries.",
                error
            )
        }
        val result = try {
            sdk.connect(device.address)
        } catch (error: Throwable) {
            try { sdk.disconnect() } catch (_: Throwable) { }
            throw IllegalStateException(
                "BIXOLON Bluetooth connection failed: ${error.message ?: error.javaClass.simpleName}",
                error
            )
        }

        // Bluetooth connection is asynchronous in the BIXOLON SDK.
        // Do not check isConnected immediately after connect(), or the app
        // can disconnect before the SDK finishes its connection handshake.
        var connected = false
        for (attempt in 0 until 60) {
            if (try { sdk.isConnected() } catch (_: Throwable) { false }) {
                connected = true
                break
            }
            try {
                Thread.sleep(250)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                break
            }
        }
        if (!connected) {
            try { sdk.disconnect() } catch (_: Throwable) { }
            val detail = result?.takeIf { it.isNotBlank() }
            throw IllegalStateException(
                detail ?: "Bluetooth connection timed out. Make sure the printer is paired, switched on, and supports Bluetooth Classic."
            )
        }
        val oldPrinter = printer
        printer = sdk
        connectedName = try { device.name ?: device.address } catch (_: SecurityException) { device.address }
        context.getSharedPreferences("labels_printer", 0).edit().putString("printer_address", device.address).apply()
        try { if (oldPrinter !== sdk) oldPrinter?.disconnect() } catch (_: Exception) { }
        return true
    }

    fun disconnect() {
        try { printer?.disconnect() } catch (_: Exception) { }
        printer = null
        connectedName = null
    }
    fun printSticker(
        context: android.content.Context,
        widthMm: Int,
        heightMm: Int,
        name: String,
        purchase: String,
        retail: String,
        code: String,
        nameSize: Float,
        retailSize: Float,
        barcodeHeight: Float,
        codeSize: Float,
        copies: Int
    ): String {
        var sdk = printer
        if (sdk == null || !isConnected()) {
            val restored = try { reconnectSaved(context) } catch (_: Exception) { false }
            sdk = printer
            if (!restored || sdk == null || !isConnected()) {
                throw IllegalStateException("Could not reconnect to the saved printer. Pair it again in Bluetooth settings.")
            }
        }
        val w = (widthMm / 25.4f * 203f).toInt().coerceAtLeast(1)
        val h = (heightMm / 25.4f * 203f).toInt().coerceAtLeast(1)
        val bitmap = createStickerBitmap(widthMm, heightMm, name, retail, code, nameSize, retailSize, barcodeHeight, codeSize)
        try {
            val prefs = context.getSharedPreferences("labels_app_settings", 0)
            val speed = when (prefs.getString("print_speed", "4.0")) {
                "2.5" -> BixolonLabelPrinter.SPEED_25IPS
                "3.0" -> BixolonLabelPrinter.SPEED_30IPS
                "5.0" -> BixolonLabelPrinter.SPEED_50IPS
                "6.0" -> BixolonLabelPrinter.SPEED_60IPS
                else -> BixolonLabelPrinter.SPEED_40IPS
            }
            val media = when (prefs.getString("media_type", "GAP")) {
                "Continuous" -> BixolonLabelPrinter.MEDIA_TYPE_CONTINUOUS
                "Black Mark" -> BixolonLabelPrinter.MEDIA_TYPE_BLACK_MARK
                else -> BixolonLabelPrinter.MEDIA_TYPE_GAP
            }
            val type = if (prefs.getString("sensor_type", "Direct Thermal") == "Thermal Transfer") BixolonLabelPrinter.PRINTING_TYPE_THERMAL_TRANSFER else BixolonLabelPrinter.PRINTING_TYPE_DIRECT_THERMAL
            val margins = (prefs.getString("print_margin", "0:0") ?: "0:0").split(":")
            sdk.setOrientation(if (prefs.getString("print_direction", "Top to bottom") == "Bottom to top") BixolonLabelPrinter.ORIENTATION_BOTTOM_TO_TOP else BixolonLabelPrinter.ORIENTATION_TOP_TO_BOTTOM)
            sdk.setPrintingType(type)
            sdk.setSpeed(speed)
            sdk.setDensity(prefs.getInt("print_density", 16).coerceIn(0, 20))
            sdk.setMargin(margins.getOrNull(0)?.toIntOrNull() ?: 0, margins.getOrNull(1)?.toIntOrNull() ?: 0)
            sdk.setOffset((prefs.getString("printer_offset", "1") ?: "1").toIntOrNull() ?: 1)
            sdk.setCutterPosition((prefs.getString("tear_offset", "1") ?: "1").toIntOrNull() ?: 1)
            sdk.clearBuffer()
            sdk.setWidth(w)
            sdk.setLength(h, 0, media, 0)
            // SDK signature: drawBitmap(bitmap, x, y, width, brightness level, dithering).
            // Keep the 203-dpi bitmap at native width; use documented brightness level 80 and disable dithering for crisp black/white artwork.
            val drawResult = sdk.drawBitmap(bitmap, 0, 0, w, 80, false)
            if (drawResult != 0) throw IllegalStateException("Could not prepare label: $drawResult")
            sdk.setAutoCutter(prefs.getString("cutting_option", "Tear off") == "Cut", prefs.getInt("auto_counting", 1).coerceAtLeast(1))
            val printResult = sdk.print(prefs.getInt("print_sets", 1).coerceIn(1, 999), copies.coerceIn(1, 999))
            if (printResult != 0) throw IllegalStateException("Print command failed: $printResult")
            return "$copies label print command sent"
        } finally {
            bitmap.recycle()
        }
    }


    fun printCustomBitmap(context: android.content.Context, bitmap: android.graphics.Bitmap, widthMm: Int, heightMm: Int, copies: Int): String {
        var sdk = printer
        if (sdk == null || !isConnected()) {
            val restored = try { reconnectSaved(context) } catch (_: Exception) { false }
            sdk = printer
            if (!restored || sdk == null || !isConnected()) throw IllegalStateException("Could not reconnect to the saved printer. Pair it again in Bluetooth settings.")
        }
        val w = (widthMm / 25.4f * 203f).toInt().coerceAtLeast(1)
        val h = (heightMm / 25.4f * 203f).toInt().coerceAtLeast(1)
        val prefs = context.getSharedPreferences("labels_app_settings", 0)
        val speed = when (prefs.getString("print_speed", "4.0")) {
            "2.5" -> BixolonLabelPrinter.SPEED_25IPS
            "3.0" -> BixolonLabelPrinter.SPEED_30IPS
            "5.0" -> BixolonLabelPrinter.SPEED_50IPS
            "6.0" -> BixolonLabelPrinter.SPEED_60IPS
            else -> BixolonLabelPrinter.SPEED_40IPS
        }
        val media = when (prefs.getString("media_type", "GAP")) {
            "Continuous" -> BixolonLabelPrinter.MEDIA_TYPE_CONTINUOUS
            "Black Mark" -> BixolonLabelPrinter.MEDIA_TYPE_BLACK_MARK
            else -> BixolonLabelPrinter.MEDIA_TYPE_GAP
        }
        val type = if (prefs.getString("sensor_type", "Direct Thermal") == "Thermal Transfer") BixolonLabelPrinter.PRINTING_TYPE_THERMAL_TRANSFER else BixolonLabelPrinter.PRINTING_TYPE_DIRECT_THERMAL
        val margins = (prefs.getString("print_margin", "0:0") ?: "0:0").split(":")
        sdk.setOrientation(if (prefs.getString("print_direction", "Top to bottom") == "Bottom to top") BixolonLabelPrinter.ORIENTATION_BOTTOM_TO_TOP else BixolonLabelPrinter.ORIENTATION_TOP_TO_BOTTOM)
        sdk.setPrintingType(type); sdk.setSpeed(speed); sdk.setDensity(prefs.getInt("print_density", 16).coerceIn(0, 20))
        sdk.setMargin(margins.getOrNull(0)?.toIntOrNull() ?: 0, margins.getOrNull(1)?.toIntOrNull() ?: 0)
        sdk.setOffset((prefs.getString("printer_offset", "1") ?: "1").toIntOrNull() ?: 1)
        sdk.setCutterPosition((prefs.getString("tear_offset", "1") ?: "1").toIntOrNull() ?: 1)
        sdk.clearBuffer(); sdk.setWidth(w); sdk.setLength(h, 0, media, 0)
        val drawResult = sdk.drawBitmap(bitmap, 0, 0, w, 80, false)
        if (drawResult != 0) throw IllegalStateException("Could not prepare image label: " + drawResult)
        sdk.setAutoCutter(prefs.getString("cutting_option", "Tear off") == "Cut", prefs.getInt("auto_counting", 1).coerceAtLeast(1))
        val printResult = sdk.print(prefs.getInt("print_sets", 1).coerceIn(1, 999), copies.coerceIn(1, 999))
        if (printResult != 0) throw IllegalStateException("Print command failed: " + printResult)
        return copies.toString() + " image label print command sent"
    }
}

@Composable
fun LabelsPrinterDialog(onDismiss: () -> Unit, onConnected: (String) -> Unit) {
    val context = LocalContext.current
    var devices by remember { mutableStateOf<List<BluetoothDevice>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var bluetoothOff by remember { mutableStateOf(false) }
    val dialogBlue = androidx.compose.ui.graphics.Color(0xFFEAF2FF)
    val navy = androidx.compose.ui.graphics.Color(0xFF1765E8)

    fun scan() {
        loading = true
        error = null
        try {
            devices = LabelsPrinterManager.findPaired(context)
            bluetoothOff = false
            if (devices.isEmpty()) error = "No paired printer found. Pair your printer in Android Bluetooth settings first."
        } catch (e: Exception) {
            bluetoothOff = e.message?.contains("Turn on Bluetooth", ignoreCase = true) == true
            error = e.message ?: "Could not find printer"
        }
        loading = false
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) scan() else error = "Bluetooth permission is required"
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 31 && ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            permission.launch(Manifest.permission.BLUETOOTH_CONNECT)
        } else scan()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = dialogBlue,
        titleContentColor = androidx.compose.ui.graphics.Color.Black,
        textContentColor = androidx.compose.ui.graphics.Color.Black,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
        title = { Text("Bluetooth Printer", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (loading) CircularProgressIndicator(color = navy)
                error?.let { Text(it, color = androidx.compose.ui.graphics.Color.Black) }
                if (bluetoothOff) {
                    Button(
                        onClick = {
                            try {
                                context.startActivity(android.content.Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                            } catch (e: Exception) { error = e.message ?: "Could not turn on Bluetooth" }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = navy, contentColor = androidx.compose.ui.graphics.Color.White),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                    ) { Text("Turn on Bluetooth") }
                }
                LazyColumn(
                    Modifier.fillMaxWidth().heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    items(devices) { device ->
                        val name = try { device.name ?: "Printer" } catch (_: SecurityException) { "Printer" }
                        Card(
                            onClick = {
                                if (!loading) {
                                    loading = true
                                    Thread {
                                        try {
                                            LabelsPrinterManager.connect(context, device)
                                            context.mainExecutor.execute {
                                                loading = false
                                                onConnected(LabelsPrinterManager.connectedName ?: name)
                                            }
                                        } catch (e: Exception) {
                                            context.mainExecutor.execute {
                                                loading = false
                                                error = e.message ?: "Connection failed"
                                            }
                                        }
                                    }.start()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.White)
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Bluetooth, null, tint = navy)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(name, color = androidx.compose.ui.graphics.Color.Black, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                                    Text(
                                        try { device.address } catch (_: Exception) { "" },
                                        color = androidx.compose.ui.graphics.Color.Black,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                Text("Connect", color = navy, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { scan() },
                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = navy, contentColor = androidx.compose.ui.graphics.Color.White)
            ) { Text("Refresh", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = navy)
            ) { Text("Close", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) }
        }
    )
}
