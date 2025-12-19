package org.example.project

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
actual fun rememberBleManager(): BleManager {
    // 這一行是 Android 專屬的魔法：取得目前的 Context
    val context = LocalContext.current
    // 建立 BleManager 時順便把 Context 傳進去
    return remember { BleManager(context) }
}