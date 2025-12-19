package org.example.project

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

@SuppressLint("MissingPermission")
actual class BleManager(private val context: Context) {
    private val _isScanning = MutableStateFlow(false)
    actual val isScanning = _isScanning.asStateFlow()

    private val _isConnected = MutableStateFlow(false)
    actual val isConnected = _isConnected.asStateFlow()

    private val _scannedDevices = MutableStateFlow<List<BleDevice>>(emptyList())
    actual val scannedDevices = _scannedDevices.asStateFlow()

    private val bluetoothAdapter: BluetoothAdapter? = (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
    private var bluetoothGatt: BluetoothGatt? = null
    private var writeCharacteristic: BluetoothGattCharacteristic? = null

    // 這裡假設你的 STM32 用的是標準 UART Service，如果不對，請換回你原本的 UUID
    private val SERVICE_UUID = UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb")
    private val CHAR_UUID = UUID.fromString("0000ffe1-0000-1000-8000-00805f9b34fb")

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device
            val name = device.name ?: "Unknown"
            val address = device.address
            val newDevice = BleDevice(name, address, device)

            val currentList = _scannedDevices.value.toMutableList()
            if (currentList.none { it.address == address }) {
                currentList.add(newDevice)
                _scannedDevices.value = currentList
            }
        }
    }

    actual fun startScan() {
        if (_isScanning.value) return
        _scannedDevices.value = emptyList()
        bluetoothAdapter?.bluetoothLeScanner?.startScan(scanCallback)
        _isScanning.value = true
        // 10秒後停止掃描
        Handler(Looper.getMainLooper()).postDelayed({ stopScan() }, 10000)
    }

    actual fun stopScan() {
        if (!_isScanning.value) return
        bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback)
        _isScanning.value = false
    }

    actual fun connect(device: BleDevice) {
        stopScan()
        val androidDevice = device.rawDevice as? BluetoothDevice ?: return
        bluetoothGatt = androidDevice.connectGatt(context, false, gattCallback)
    }

    actual fun disconnect() {
        bluetoothGatt?.disconnect()
        bluetoothGatt?.close()
        bluetoothGatt = null
        _isConnected.value = false
    }

    actual fun sendIntData(value: Int) {
        val gatt = bluetoothGatt ?: return
        val char = writeCharacteristic ?: return

        // 將 Int 轉為 4 bytes (Little Endian)
        val bytes = ByteArray(4)
        bytes[0] = (value and 0xFF).toByte()
        bytes[1] = ((value shr 8) and 0xFF).toByte()
        bytes[2] = ((value shr 16) and 0xFF).toByte()
        bytes[3] = ((value shr 24) and 0xFF).toByte()

        char.value = bytes
        gatt.writeCharacteristic(char)
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                _isConnected.value = true
                gatt.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                _isConnected.value = false
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            // 嘗試尋找可寫入的特徵值
            val service = gatt.getService(SERVICE_UUID)
            writeCharacteristic = service?.getCharacteristic(CHAR_UUID)
            // 如果找不到特定 UUID，也可以隨便找一個可寫的 (備用方案)
            if (writeCharacteristic == null) {
                gatt.services.forEach { s ->
                    s.characteristics.forEach { c ->
                        if ((c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) > 0 ||
                            (c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) > 0) {
                            writeCharacteristic = c
                            return@forEach
                        }
                    }
                }
            }
        }
    }
}