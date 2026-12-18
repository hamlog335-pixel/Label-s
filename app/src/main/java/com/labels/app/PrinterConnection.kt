package com.labels.app

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.content.pm.PackageManager
import android.os.Build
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

    fun isConnected(): Boolean = try { printer?.isConnected() == true } catch (_: Exception) { false }

    fun findPaired(context: android.content.Context): List<BluetoothDevice> {
        val sdk = printer ?: BixolonLabelPrinter(context.applicationContext).also { printer = it }
        return sdk.findBluetoothPrinters().toList()
    }

    fun connect(context: android.content.Context, device: BluetoothDevice): Boolean {
        val sdk = BixolonLabelPrinter(context.applicationContext)
        val result = sdk.connect(device.address)
        if (!sdk.isConnected()) throw IllegalStateException(result.ifBlank { "پرنٹر سے رابطہ نہیں ہو سکا" })
        try { printer?.disconnect() } catch (_: Exception) { }
        printer = sdk
        connectedName = try { device.name ?: device.address } catch (_: SecurityException) { device.address }
        context.getSharedPreferences("labels_printer", 0).edit().putString("printer_address", device.address).apply()
        return true
    }
}

@Composable
fun LabelsPrinterDialog(onDismiss: () -> Unit, onConnected: (String) -> Unit) {
    val context = LocalContext.current
    var devices by remember { mutableStateOf<List<BluetoothDevice>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun scan() {
        loading = true
        error = null
        try {
            devices = LabelsPrinterManager.findPaired(context)
            if (devices.isEmpty()) error = "کوئی پیئر شدہ پرنٹر نہیں ملا۔ پہلے فون کی بلوٹوتھ سیٹنگ میں پرنٹر جوڑیں۔"
        } catch (e: Exception) { error = e.message ?: "پرنٹر تلاش نہیں ہو سکا" }
        loading = false
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) scan() else error = "بلوٹوتھ کی اجازت ضروری ہے"
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 31 && ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            permission.launch(Manifest.permission.BLUETOOTH_CONNECT)
        } else scan()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("بلوٹوتھ پرنٹر") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (loading) CircularProgressIndicator()
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                LazyColumn(Modifier.heightIn(max = 280.dp)) {
                    items(devices) { device ->
                        val name = try { device.name ?: "پرنٹر" } catch (_: SecurityException) { "پرنٹر" }
                        Card(onClick = {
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
                                            error = e.message ?: "کنکشن ناکام"
                                        }
                                    }
                                }.start()
                            }
                        }, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Bluetooth, null)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(name)
                                    Text(try { device.address } catch (_: Exception) { "" }, style = MaterialTheme.typography.bodySmall)
                                }
                                Text("Connect")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { scan() }) { Text("دوبارہ تلاش کریں") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("بند کریں") } }
    )
}
