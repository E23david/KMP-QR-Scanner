@file:OptIn(ExperimentalForeignApi::class)

package org.example.project

import kotlinx.cinterop.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import platform.CoreBluetooth.*
import platform.Foundation.*
import platform.darwin.NSObject

actual class BleManager {
    private val _isScanning = MutableStateFlow(false)
    actual val isScanning = _isScanning.asStateFlow()

    private val _isConnected = MutableStateFlow(false)
    actual val isConnected = _isConnected.asStateFlow()

    private val _scannedDevices = MutableStateFlow<List<BleDevice>>(emptyList())
    actual val scannedDevices = _scannedDevices.asStateFlow()

    private var centralManager: CBCentralManager? = null
    private var activePeripheral: CBPeripheral? = null
    private var writeCharacteristic: CBCharacteristic? = null

    private val delegate = CentralManagerDelegate()

    init {
        // 初始化藍牙中心
        centralManager = CBCentralManager(delegate = delegate, queue = null)
    }

    actual fun startScan() {
        if (centralManager?.state == CBManagerStatePoweredOn) {
            _scannedDevices.value = emptyList()
            centralManager?.scanForPeripheralsWithServices(null, null)
            _isScanning.value = true
        }
    }

    actual fun stopScan() {
        centralManager?.stopScan()
        _isScanning.value = false
    }

    actual fun connect(device: BleDevice) {
        val peripheral = device.rawDevice as? CBPeripheral ?: return
        stopScan()
        activePeripheral = peripheral
        activePeripheral?.delegate = delegate
        centralManager?.connectPeripheral(peripheral, null)
    }

    actual fun disconnect() {
        activePeripheral?.let {
            centralManager?.cancelPeripheralConnection(it)
        }
        activePeripheral = null
        _isConnected.value = false
    }

    actual fun sendIntData(value: Int) {
        val peripheral = activePeripheral ?: return
        val char = writeCharacteristic ?: return

        // 轉換 Int 為 NSData
        val bytes = ByteArray(4)
        bytes[0] = (value and 0xFF).toByte()
        bytes[1] = ((value shr 8) and 0xFF).toByte()
        bytes[2] = ((value shr 16) and 0xFF).toByte()
        bytes[3] = ((value shr 24) and 0xFF).toByte()

        val data = bytes.usePinned { pinned ->
            NSData.dataWithBytes(pinned.addressOf(0), 4.toULong())
        }

        peripheral.writeValue(data, forCharacteristic = char, type = CBCharacteristicWriteWithResponse)
    }

    // iOS 藍牙代理 (回呼函式)
    private inner class CentralManagerDelegate : NSObject(), CBCentralManagerDelegateProtocol, CBPeripheralDelegateProtocol {

        override fun centralManagerDidUpdateState(central: CBCentralManager) {
            if (central.state != CBManagerStatePoweredOn) {
                _isScanning.value = false
                _isConnected.value = false
            }
        }

        override fun centralManager(central: CBCentralManager, didDiscoverPeripheral: CBPeripheral, advertisementData: Map<Any?, *>, RSSI: NSNumber) {
            val name = didDiscoverPeripheral.name ?: "Unknown"
            val uuid = didDiscoverPeripheral.identifier.UUIDString

            val newDevice = BleDevice(name, uuid, didDiscoverPeripheral)
            val currentList = _scannedDevices.value.toMutableList()

            if (currentList.none { it.address == uuid }) {
                currentList.add(newDevice)
                _scannedDevices.value = currentList
            }
        }

        // --- 修正的地方在這裡 ---
        override fun centralManager(central: CBCentralManager, didConnectPeripheral: CBPeripheral) {
            _isConnected.value = true
            // 之前錯寫成 peripheral，現在改成正確的參數名稱 didConnectPeripheral
            didConnectPeripheral.discoverServices(null)
        }

        override fun centralManager(central: CBCentralManager, didDisconnectPeripheral: CBPeripheral, error: NSError?) {
            _isConnected.value = false
            activePeripheral = null
        }

        override fun peripheral(peripheral: CBPeripheral, didDiscoverServices: NSError?) {
            peripheral.services?.forEach { service ->
                val s = service as CBService
                peripheral.discoverCharacteristics(null, forService = s)
            }
        }

        override fun peripheral(peripheral: CBPeripheral, didDiscoverCharacteristicsForService: CBService, error: NSError?) {
            didDiscoverCharacteristicsForService.characteristics?.forEach { char ->
                val c = char as CBCharacteristic
                if ((c.properties and (CBCharacteristicPropertyWrite or CBCharacteristicPropertyWriteWithoutResponse)) != 0.toULong()) {
                    writeCharacteristic = c
                }
            }
        }
    }
}