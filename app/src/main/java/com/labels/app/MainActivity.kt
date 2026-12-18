package com.labels.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class StickerSize(val label: String, val width: Int, val height: Int)
private val sizes = listOf(
    StickerSize("30 × 19", 30, 19),
    StickerSize("38 × 28", 38, 28),
    StickerSize("50 × 50", 50, 50)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { LabelsApp() }
    }
}

@Composable
private fun LabelsApp() {
    var selected by remember { mutableStateOf<StickerSize?>(null) }
    BackHandler(enabled = selected != null) { selected = null }
    MaterialTheme(colorScheme = lightColorScheme(
        primary = Color(0xFF19365B),
        background = Color(0xFFF4F6FA),
        surface = Color.White
    )) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFFF4F6FA)) {
            if (selected == null) {
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(Modifier.height(24.dp))
                    Text("Labels", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color(0xFF19365B))
                    Spacer(Modifier.height(6.dp))
                    Text("اسٹیکر کا سائز منتخب کریں", fontSize = 15.sp, color = Color(0xFF68778C))
                    Spacer(Modifier.height(34.dp))
                    sizes.forEach { item ->
                        Card(
                            Modifier.fillMaxWidth().height(112.dp).clickable { selected = item },
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(2.dp)
                        ) {
                            Row(
                                Modifier.fillMaxSize().padding(horizontal = 22.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(item.label, fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Color(0xFF19365B))
                                    Text("اسٹیکر ڈیزائن", fontSize = 14.sp, color = Color(0xFF758398))
                                }
                                Box(Modifier.size(46.dp).background(Color(0xFFEAF0F8), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                                    Text("›", fontSize = 32.sp, color = Color(0xFF19365B))
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
            } else {
                PreviewScreen(selected!!) { selected = null }
            }
        }
    }
}

@Composable
private fun PreviewScreen(size: StickerSize, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "واپس") }
            Text("Labels", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF19365B))
        }
        Text("${size.label} mm", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            StickerPreview(size)
        }
        Text("یہ صرف ابتدائی پریویو ہے۔", Modifier.align(Alignment.CenterHorizontally), color = Color(0xFF68778C))
        Spacer(Modifier.height(18.dp))
    }
}

@Composable
private fun StickerPreview(size: StickerSize) {
    val ratio = size.width.toFloat() / size.height.toFloat()
    val width = if (ratio >= 1f) 300.dp else 230.dp
    Column(
        Modifier.width(width).aspectRatio(ratio).background(Color.White, RoundedCornerShape(3.dp))
            .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(3.dp)).padding(9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly
    ) {
        Text("نمونہ اسٹیکر", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Black)
        Text("مصنوعات کا نام", fontSize = 12.sp, color = Color.Black)
        Text("MRP 320", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.Black)
        Canvas(Modifier.fillMaxWidth().height(if (size.height <= 20) 25.dp else 48.dp)) {
            val pattern = listOf(2f,1f,3f,1f,1f,2f,4f,1f,2f,1f,3f,1f,2f,4f,1f,1f,3f,2f,1f,4f,2f,1f,1f,3f,2f,4f,1f,2f,1f,3f,1f,2f)
            val unit = size.width / pattern.sum()
            var x = 0f
            pattern.forEachIndexed { index, value ->
                val barWidth = value * unit
                if (index % 2 == 0) drawRect(Color.Black, Offset(x, 0f), androidx.compose.ui.geometry.Size(barWidth, this.size.height))
                x += barWidth
            }
        }
        Text("123456789012", fontSize = 10.sp, color = Color.Black, letterSpacing = 1.5.sp)
    }
}
