@file:OptIn(ExperimentalForeignApi::class)

package org.example.project

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.interop.UIKitView
import kotlinx.cinterop.*
import platform.AVFoundation.*
import platform.Foundation.*
import platform.UIKit.*
import platform.darwin.*

@Composable
actual fun QRCamera(
    modifier: Modifier,
    onQrCodeScanned: (String) -> Unit
) {
    // 🔥 關鍵修正：使用 remember 把協調器存起來，避免被記憶體回收機制殺掉
    val coordinator = remember { ScannerCoordinator(onQrCodeScanned) }

    UIKitView(
        factory = {
            val cameraView = UIView()
            cameraView.backgroundColor = UIColor.blackColor

            val captureSession = AVCaptureSession()
            val videoPreviewLayer = AVCaptureVideoPreviewLayer(session = captureSession)

            videoPreviewLayer.videoGravity = AVLayerVideoGravityResizeAspectFill
            videoPreviewLayer.frame = UIScreen.mainScreen.bounds
            cameraView.layer.addSublayer(videoPreviewLayer)

            val queue = dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT.toLong(), 0.toULong())

            dispatch_async(queue) {
                val device = AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeVideo)

                if (device != null) {
                    try {
                        val input = AVCaptureDeviceInput.deviceInputWithDevice(device, null)

                        if (input != null && captureSession.canAddInput(input)) {
                            captureSession.addInput(input)
                        }

                        val metadataOutput = AVCaptureMetadataOutput()
                        if (captureSession.canAddOutput(metadataOutput)) {
                            captureSession.addOutput(metadataOutput)

                            // 🔥 這裡使用外面傳進來的 coordinator，而不是在裡面 new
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