package org.example.project

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

// 這裡我們告訴電腦：我們預期有一個叫做 QRCamera 的相機功能
// 但具體怎麼做，等各個平台自己去實作 (actual)
@Composable
expect fun QRCamera(
    modifier: Modifier = Modifier,
    onQrCodeScanned: (String) -> Unit
)

