package org.example.project

import androidx.compose.runtime.Composable

// 告訴電腦：每個平台都會有一個叫 rememberBleManager 的函式，請去實作它
@Composable
expect fun rememberBleManager(): BleManager