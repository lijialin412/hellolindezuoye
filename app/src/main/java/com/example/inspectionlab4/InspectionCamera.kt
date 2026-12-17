@file:Suppress("DEPRECATION")

package com.example.inspectionlab4

import android.hardware.Camera
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
internal fun InspectionCamera(onBack: () -> Unit, onPhoto: (ByteArray) -> Unit) {
    var camera by remember { mutableStateOf<Camera?>(null) }
    var shooting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val photoCallback by rememberUpdatedState(onPhoto)

    fun releaseCamera() {
        camera?.release()
        camera = null
        shooting = false
    }

    DisposableEffect(Unit) { onDispose { releaseCamera() } }
    Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        PageHeading("拍照", onBack)
        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            factory = { context ->
                SurfaceView(context).apply {
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            try {
                                val info = Camera.CameraInfo()
                                val id = (0 until Camera.getNumberOfCameras()).first { index ->
                                    Camera.getCameraInfo(index, info)
                                    info.facing == Camera.CameraInfo.CAMERA_FACING_BACK
                                }
                                val opened = Camera.open(id)
                                camera = opened
                                val rotation = when (display?.rotation) {
                                    Surface.ROTATION_90 -> 90
                                    Surface.ROTATION_180 -> 180
                                    Surface.ROTATION_270 -> 270
                                    else -> 0
                                }
                                val angle = (info.orientation - rotation + 360) % 360
                                opened.setDisplayOrientation(angle)
                                opened.parameters = opened.parameters.apply { setRotation(angle) }
                                opened.setPreviewDisplay(holder)
                                opened.startPreview()
                            } catch (_: Exception) {
                                releaseCamera()
                                error = "相机暂时无法打开，可返回使用相册"
                            }
                        }

                        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
                        override fun surfaceDestroyed(holder: SurfaceHolder) { releaseCamera() }
                    })
                }
            },
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            enabled = camera != null && !shooting,
            modifier = Modifier.padding(top = 16.dp).testTag("shutter"),
            onClick = {
                val activeCamera = camera ?: return@Button
                shooting = true
                try {
                    activeCamera.takePicture(null, null) { data, source ->
                        if (camera === source) photoCallback(data)
                    }
                } catch (_: Exception) {
                    releaseCamera()
                    error = "拍照失败，请返回后重试"
                }
            },
        ) { Text("拍照") }
    }
}
