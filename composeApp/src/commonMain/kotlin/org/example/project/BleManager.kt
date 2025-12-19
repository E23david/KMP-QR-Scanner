package org.example.project

import kotlinx.coroutines.flow.StateFlow

data class BleDevice(val name: String, val address: String, val rawDevice: Any? = null)

expect class BleManager {
    val isScanning: StateFlow<Boolean>
    val isConnected: StateFlow<Boolean>
    val scannedDevices: StateFlow<List<BleDevice>>

    fun startScan()
    fun stopScan()
    fun connect(device: BleDevice)
    fun disconnect()
    // 這裡我們還原你之前的邏輯：傳送 32-bit 整數
    fun sendIntData(value: Int)
}