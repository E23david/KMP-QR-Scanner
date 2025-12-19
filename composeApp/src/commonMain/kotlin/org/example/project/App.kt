@file:OptIn(ExperimentalMaterial3Api::class)

package org.example.project

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
@Preview
fun App() {
    MaterialTheme {
        val bleManager = rememberBleManager()
        QRScannerWithDrawer(bleManager)
    }
}

@Composable
fun QRScannerWithDrawer(bleManager: BleManager) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    var currentScreen by remember { mutableStateOf("scan") }
    val isConnected by bleManager.isConnected.collectAsState()

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(modifier = Modifier.width(280.dp)) {
                DrawerContent(
                    currentScreen = currentScreen,
                    onScreenSelected = { screen -> currentScreen = screen }
                )
            }
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(when (currentScreen) {
                            "scan" -> "QR Code 掃描器"
                            "settings" -> "藍牙設定"
                            "about" -> "關於"
                            else -> "QR Code 掃描器"
                        })
                    },
                    navigationIcon = {
                        IconButton(onClick = { /* 如需開啟選單可在此實作 */ }) {
                            Icon(Icons.Default.Menu, contentDescription = "選單")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color(0xFF2196F3),
                        titleContentColor = Color.White,
                        navigationIconContentColor = Color.White
                    )
                )
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                when (currentScreen) {
                    "scan" -> ScanScreen(bleManager = bleManager, isConnected = isConnected)
                    "settings" -> SettingsScreen(bleManager = bleManager, isConnected = isConnected)
                    "about" -> AboutScreen()
                }
            }
        }
    }
}

@Composable
fun DrawerContent(currentScreen: String, onScreenSelected: (String) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().background(Color(0xFF1E1E1E))
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().background(Color(0xFF2196F3)).padding(24.dp)
        ) {
            Column {
                Icon(Icons.Default.Home, null, modifier = Modifier.size(48.dp), tint = Color.White)
                Spacer(modifier = Modifier.height(8.dp))
                Text("QR Scanner", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("KMP 藍牙版", fontSize = 14.sp, color = Color.White.copy(alpha = 0.8f))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        DrawerMenuItem(Icons.Default.Home, "掃描", currentScreen == "scan") { onScreenSelected("scan") }
        DrawerMenuItem(Icons.Default.Settings, "設定 (藍牙)", currentScreen == "settings") { onScreenSelected("settings") }
        DrawerMenuItem(Icons.Default.Info, "關於", currentScreen == "about") { onScreenSelected("about") }
    }
}

@Composable
fun DrawerMenuItem(icon: ImageVector, title: String, isSelected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(if (isSelected) Color(0xFF2196F3).copy(alpha = 0.2f) else Color.Transparent)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, title, tint = if (isSelected) Color(0xFF2196F3) else Color.White, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(16.dp))
            Text(title, fontSize = 16.sp, color = if (isSelected) Color(0xFF2196F3) else Color.White)
        }
    }
}

@Composable
fun ScanScreen(bleManager: BleManager, isConnected: Boolean) {
    var scannedText by remember { mutableStateOf("") }
    var scanHistory by remember { mutableStateOf(listOf<String>()) }
    var isCameraEnabled by remember { mutableStateOf(true) }
    var lastRawQr by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().background(Color(0xFF1E1E1E))) {
        // === 相機區塊 ===
        Box(
            modifier = Modifier.fillMaxWidth().weight(0.6f).background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (isCameraEnabled) {
                QRCamera(
                    modifier = Modifier.fillMaxSize(),
                    onQrCodeScanned = { rawQrText ->
                        // 防止重複觸發
                        if (lastRawQr != rawQrText) {
                            lastRawQr = rawQrText

                            try {
                                val regex = Regex("(?i)(v3|v7)[:\\s-]?(\\d+)")
                                val match = regex.find(rawQrText)

                                var packet32Bit: Int = 0
                                var displayLabel = ""

                                if (match != null) {
                                    // 🟢 情況 A: 標準格式 (v3:100)
                                    val typeStr = match.groupValues[1].lowercase()
                                    val valueStr = match.groupValues[2]
                                    val value = valueStr.toInt()
                                    val id = if (typeStr == "v3") 0x03 else 0x07

                                    // 正常打包
                                    packet32Bit = (id shl 24) or (value and 0xFFFFFF)
                                    displayLabel = "標準指令"
                                } else {
                                    // 🟡 情況 B: 台鐵車票/發票/任何亂碼
                                    // 強制將字串雜湊值轉為 Int (暴力轉換)
                                    packet32Bit = rawQrText.hashCode()
                                    displayLabel = "雜湊轉換"
                                }

                                // 轉成 Hex 字串 (例如 0xA1B2C3D4)
                                val hexString = "0x" + packet32Bit.toUInt().toString(16).uppercase().padStart(8, '0')

                                // 更新 UI
                                scannedText = "$hexString ($displayLabel)"
                                scanHistory = listOf(hexString) + scanHistory.take(19)

                                // 🔥 無論什麼格式，通通發送！
                                if (isConnected) {
                                    bleManager.sendIntData(packet32Bit)
                                    println("藍牙發送 [$displayLabel]: $hexString")
                                }

                            } catch (e: Exception) {
                                println("Error: ${e.message}")
                            }
                        }
                    }
                )
                Box(modifier = Modifier.size(250.dp).border(3.dp, Color(0xFF4CAF50), RoundedCornerShape(12.dp)))

                Text(
                    text = if(isConnected) "已連線" else "⚠️ 未連線",
                    color = Color.White,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 32.dp)
                        .background(if(isConnected) Color.Black.copy(0.6f) else Color.Red.copy(0.8f), RoundedCornerShape(8.dp))
                        .padding(12.dp, 6.dp)
                )
            } else {
                Text("相機已暫停", color = Color.Gray)
            }

            FloatingActionButton(
                onClick = { isCameraEnabled = !isCameraEnabled },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                containerColor = Color(0xFF2196F3)
            ) {
                Icon(if (isCameraEnabled) Icons.Default.Close else Icons.Default.PlayArrow, null, tint = Color.White)
            }
        }

        Divider(color = Color.Gray, thickness = 2.dp)

        // === 底部資訊 ===
        Column(modifier = Modifier.fillMaxWidth().weight(0.4f).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(12.dp).background(if (isConnected) Color.Green else Color.Red, CircleShape))
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isConnected) "已連線 STM32" else "未連線", color = Color.White, fontSize = 14.sp)
            }
            Spacer(modifier = Modifier.height(16.dp))

            // 最新掃描 (顯示轉換後的 Hex)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(Color(0xFF2C2C2C))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("發送數據 (Hex):", color = Color.White, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (scannedText.isEmpty()) "等待掃描..." else scannedText,
                        color = Color(0xFF4CAF50),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))

            // 歷史紀錄
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(scanHistory) { item ->
                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(Color(0xFF3C3C3C))) {
                        Text(item, color = Color.LightGray, modifier = Modifier.padding(12.dp), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(bleManager: BleManager, isConnected: Boolean) {
    val scannedDevices by bleManager.scannedDevices.collectAsState()
    val isScanning by bleManager.isScanning.collectAsState()

    Column(modifier = Modifier.fillMaxSize().background(Color(0xFF1E1E1E)).padding(16.dp)) {
        Text("藍牙裝置搜尋", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(modifier = Modifier.height(16.dp))

        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(Color(0xFF2C2C2C))) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("狀態: ${if (isConnected) "已連線" else "未連線"}", color = if(isConnected) Color.Green else Color.Red)
                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = { if (isScanning) bleManager.stopScan() else bleManager.startScan() },
                    colors = ButtonDefaults.buttonColors(containerColor = if(isScanning) Color.Red else Color(0xFF2196F3)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(if(isScanning) Icons.Default.Close else Icons.Default.Search, null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isScanning) "停止搜尋" else "搜尋藍牙裝置")
                }
                if (isScanning) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        if (scannedDevices.isEmpty()) {
            Text("尚未發現裝置...", color = Color.Gray)
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(scannedDevices) { device ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { bleManager.connect(device) },
                        colors = CardDefaults.cardColors(Color(0xFF3C3C3C))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(device.name, color = Color.White, fontWeight = FontWeight.Bold)
                            Text(device.address, color = Color.Gray, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AboutScreen() {
    Column(modifier = Modifier.fillMaxSize().background(Color(0xFF1E1E1E)).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(modifier = Modifier.height(32.dp))
        Icon(Icons.Default.Info, null, modifier = Modifier.size(100.dp), tint = Color(0xFF2196F3))
        Spacer(modifier = Modifier.height(24.dp))
        Text("QR Code 掃描器", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text("Version 2.0 (Universal Hex)", fontSize = 16.sp, color = Color.Gray)
    }
}