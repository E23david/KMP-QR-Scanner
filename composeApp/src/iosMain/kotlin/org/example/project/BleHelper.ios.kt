package org.example.project

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

@Composable
actual fun rememberBleManager(): BleManager {
    // iOS 不需要 Context，直接 new 一個出來
    return remember { BleManager() }
}