@file:OptIn(ExperimentalForeignApi::class) // 1. 加上這個通行證

package org.example.project

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.interop.UIKitView
import kotlinx.cinterop.*
import platform.AVFoundation.*
import platform.Foundation.*
import platform.UIKit.*
import platform.darwin.* // 2. 加上這個引用 (解決 NSObject 和 dispatch)

@Composable
actual fun QRCamera(
    modifier: Modifier,
    onQrCodeScanned: (String) -> Unit
) {
    UIKitView(
        factory = {
            val cameraView = UIView()
            cameraView.backgroundColor = UIColor.blackColor

            val captureSession = AVCaptureSession()
            val videoPreviewLayer = AVCaptureVideoPreviewLayer(session = captureSession)

            videoPreviewLayer.videoGravity = AVLayerVideoGravityResizeAspectFill
            videoPreviewLayer.frame = UIScreen.mainScreen.bounds
            cameraView.layer.addSublayer(videoPreviewLayer)

            // 3. 修正 dispatch 的型別問題 (.toLong(), .toULong())
            val queue = dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT.toLong(), 0.toULong())

            dispatch_async(queue) {
                val device = AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeVideo)

                if (device != null) {
                    try {
                        // 4. 修正輸入裝置的 Null 檢查
                        val input = AVCaptureDeviceInput.deviceInputWithDevice(device, null)

                        // 必須確認 input 不是 null 才能加入 session
                        if (input != null && captureSession.canAddInput(input)) {
                            captureSession.addInput(input)
                        }

                        val metadataOutput = AVCaptureMetadataOutput()
                        if (captureSession.canAddOutput(metadataOutput)) {
                            captureSession.addOutput(metadataOutput)

                            val coordinator = ScannerCoordinator(onQrCodeScanned)
                            metadataOutput.setMetadataObjectsDelegate(coordinator, dispatch_get_main_queue())
                            metadataOutput.setMetadataObjectTypes(listOf(AVMetadataObjectTypeQRCode))
                        }

                        captureSession.startRunning()
                    } catch (e: Exception) {
                        println("Error starting camera: ${e.message}")
                    }
                }
            }
            cameraView
        },
        modifier = modifier
    )
}

// 協調器：負責接收掃描結果
class ScannerCoordinator(val onScanned: (String) -> Unit) : NSObject(), AVCaptureMetadataOutputObjectsDelegateProtocol {
    override fun captureOutput(
        output: AVCaptureOutput,
        didOutputMetadataObjects: List<*>,
        fromConnection: AVCaptureConnection
    ) {
        if (didOutputMetadataObjects.isNotEmpty()) {
            val metadataObject = didOutputMetadataObjects.first() as? AVMetadataMachineReadableCodeObject
            metadataObject?.stringValue?.let {
                onScanned(it)
            }
        }
    }
}