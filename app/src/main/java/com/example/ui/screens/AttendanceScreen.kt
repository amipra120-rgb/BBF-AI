package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.location.Location
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.Formatters
import com.example.data.local.AttendanceEntity
import com.example.ui.BbfViewModel
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldProfit
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

@SuppressLint("MissingPermission")
@Composable
fun AttendanceScreen(
    viewModel: BbfViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val staff by viewModel.staff.collectAsStateWithLifecycle()
    val attendance by viewModel.attendance.collectAsStateWithLifecycle()
    val store by viewModel.store.collectAsStateWithLifecycle()

    var hasCameraPerm by remember {
        mutableStateOf(com.example.core.PermissionsHelper.hasCamera(context))
    }
    var hasLocPerm by remember {
        mutableStateOf(com.example.core.PermissionsHelper.hasLocation(context))
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { res ->
        hasCameraPerm = res[Manifest.permission.CAMERA] ?: com.example.core.PermissionsHelper.hasCamera(context)
        hasLocPerm = (res[Manifest.permission.ACCESS_FINE_LOCATION] == true) ||
            (res[Manifest.permission.ACCESS_COARSE_LOCATION] == true) ||
            com.example.core.PermissionsHelper.hasLocation(context)
        if (!hasCameraPerm || !hasLocPerm) {
            viewModel.showMessage("Grant Camera & Location in App Settings for verified attendance.")
        }
    }

    var useFrontCamera by remember { mutableStateOf(true) }
    var selectedStaffId by remember { mutableStateOf(staff.firstOrNull()?.staffId.orEmpty()) }
    var dayStatus by remember { mutableStateOf("FULL_DAY") }
    var capturedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var currentLat by remember { mutableStateOf(0.0) }
    var currentLng by remember { mutableStateOf(0.0) }
    var distanceMeters by remember { mutableStateOf(-1.0) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    val activeStaff = staff.firstOrNull { it.staffId == selectedStaffId } ?: staff.firstOrNull()
    val radius = store?.geofenceRadiusMeters ?: 150.0
    val insideGeofence = distanceMeters >= 0 && distanceMeters <= radius

    fun fetchLocation() {
        if (!hasLocPerm) return
        val client = LocationServices.getFusedLocationProviderClient(context)
        client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
            .addOnSuccessListener { loc ->
                if (loc != null) {
                    currentLat = loc.latitude
                    currentLng = loc.longitude
                    val sLat = store?.shopLat ?: 0.0
                    val sLng = store?.shopLng ?: 0.0
                    if (sLat != 0.0 || sLng != 0.0) {
                        val out = FloatArray(1)
                        Location.distanceBetween(loc.latitude, loc.longitude, sLat, sLng, out)
                        distanceMeters = out[0].toDouble()
                    } else {
                        distanceMeters = -1.0
                    }
                }
            }
    }

    LaunchedEffect(hasLocPerm) {
        if (hasLocPerm) fetchLocation()
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Text("Live Camera Attendance", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = { useFrontCamera = !useFrontCamera }) {
                Icon(Icons.Filled.Cameraswitch, contentDescription = "Switch front/rear camera")
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                if (!hasCameraPerm || !hasLocPerm) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = AmberWarn.copy(alpha = 0.16f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Camera & GPS permissions enable live photo & geofence verification.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { permLauncher.launch(com.example.core.PermissionsHelper.RUNTIME_PERMISSIONS) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) { Text("Allow") }
                                OutlinedButton(
                                    onClick = { com.example.core.PermissionsHelper.openAppSettings(context) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) { Text("App Settings") }
                            }
                        }
                    }
                }
            }

            if (staff.isEmpty()) {
                item {
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                        Text("Add salesmen in ERP → Staff Management first to mark attendance.", modifier = Modifier.padding(16.dp))
                    }
                }
            } else {
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        staff.forEach { s ->
                            FilterChip(
                                selected = activeStaff?.staffId == s.staffId,
                                onClick = { selectedStaffId = s.staffId },
                                label = { Text(s.name) }
                            )
                        }
                    }
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = dayStatus == "FULL_DAY", onClick = { dayStatus = "FULL_DAY" }, label = { Text("Full Day") })
                        FilterChip(selected = dayStatus == "HALF_DAY", onClick = { dayStatus = "HALF_DAY" }, label = { Text("Half Day") })
                        Spacer(Modifier.weight(1f))
                        AssistChip(
                            onClick = { fetchLocation() },
                            leadingIcon = { Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = {
                                Text(
                                    when {
                                        currentLat == 0.0 -> "Get GPS"
                                        distanceMeters < 0 -> "GPS OK"
                                        insideGeofence -> "${distanceMeters.toInt()}m (IN)"
                                        else -> "${distanceMeters.toInt()}m (OUT)"
                                    },
                                    color = if (insideGeofence) EmeraldProfit else if (distanceMeters > radius) CrimsonAlert else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        )
                    }
                }

                // Live CameraX Preview or Captured Photo
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = capturedBitmap
                        if (bmp != null) {
                            Image(bitmap = bmp.asImageBitmap(), contentDescription = "Attendance selfie", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        } else if (hasCameraPerm) {
                            AndroidView(
                                factory = { ctx -> PreviewView(ctx) },
                                update = { previewView ->
                                    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                                    cameraProviderFuture.addListener({
                                        val provider = cameraProviderFuture.get()
                                        val preview = Preview.Builder().build().also {
                                            it.surfaceProvider = previewView.surfaceProvider
                                        }
                                        val capture = ImageCapture.Builder().build()
                                        imageCapture = capture
                                        val selector = if (useFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                                        runCatching {
                                            provider.unbindAll()
                                            provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                                        }
                                    }, ContextCompat.getMainExecutor(context))
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(48.dp))
                        }
                    }
                }

                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (capturedBitmap == null) {
                            Button(
                                onClick = {
                                    val cap = imageCapture ?: return@Button
                                    cap.takePicture(
                                        ContextCompat.getMainExecutor(context),
                                        object : ImageCapture.OnImageCapturedCallback() {
                                            override fun onCaptureSuccess(image: ImageProxy) {
                                                val raw = image.toBitmap()
                                                image.close()
                                                capturedBitmap = stampPhoto(raw, activeStaff?.name.orEmpty(), dayStatus, distanceMeters)
                                            }
                                            override fun onError(exception: ImageCaptureException) {
                                                viewModel.showMessage("Camera capture failed: ${exception.message}")
                                            }
                                        }
                                    )
                                },
                                enabled = hasCameraPerm,
                                modifier = Modifier.weight(1f).height(52.dp)
                            ) {
                                Icon(Icons.Filled.CameraAlt, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Capture Photo")
                            }
                        } else {
                            OutlinedButton(
                                onClick = { capturedBitmap = null },
                                modifier = Modifier.weight(1f).height(52.dp)
                            ) { Text("Retake") }
                            Button(
                                onClick = {
                                    val member = activeStaff ?: return@Button
                                    val now = System.currentTimeMillis()
                                    val file = File(context.filesDir, "att_${member.staffId}_${now}.jpg")
                                    FileOutputStream(file).use { out ->
                                        capturedBitmap!!.compress(Bitmap.CompressFormat.JPEG, 85, out)
                                    }
                                    viewModel.markAttendance(
                                        AttendanceEntity(
                                            attendanceId = "att_${UUID.randomUUID()}",
                                            staffId = member.staffId,
                                            staffName = member.name,
                                            dayKey = Formatters.dayKey(now),
                                            monthKey = Formatters.monthKey(now),
                                            status = dayStatus,
                                            photoPath = file.absolutePath,
                                            latitude = currentLat,
                                            longitude = currentLng,
                                            distanceMeters = distanceMeters,
                                            insideGeofence = insideGeofence,
                                            verifiedAt = now
                                        )
                                    )
                                    capturedBitmap = null
                                },
                                modifier = Modifier.weight(1f).height(52.dp)
                            ) { Text("Save Verified") }
                        }
                    }
                }
            }

            item {
                Text("ATTENDANCE REGISTER (${attendance.size})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            items(attendance, key = { it.attendanceId }) { rec ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (rec.photoPath.isNotBlank() && File(rec.photoPath).exists()) {
                            AsyncImage(model = File(rec.photoPath), contentDescription = rec.staffName, contentScale = ContentScale.Crop, modifier = Modifier.size(50.dp).clip(RoundedCornerShape(10.dp)))
                        } else {
                            Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = EmeraldProfit)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("${rec.staffName} • ${rec.status.replace('_', ' ')}", fontWeight = FontWeight.SemiBold)
                            Text(Formatters.dateTime(rec.verifiedAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (rec.distanceMeters >= 0) {
                                Text(
                                    if (rec.insideGeofence) "GPS Verified (${rec.distanceMeters.toInt()}m from shop)" else "Outside geofence (${rec.distanceMeters.toInt()}m)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (rec.insideGeofence) EmeraldProfit else CrimsonAlert
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun stampPhoto(source: Bitmap, staffName: String, status: String, distance: Double): Bitmap {
    val mutable = source.copy(Bitmap.Config.ARGB_8888, true)
    val c = Canvas(mutable)
    val bg = Paint().apply { color = Color.argb(175, 6, 10, 18) }
    val barH = (mutable.height * 0.14f).coerceAtLeast(60f)
    c.drawRect(0f, mutable.height - barH, mutable.width.toFloat(), mutable.height.toFloat(), bg)
    val txt = Paint().apply {
        color = Color.rgb(242, 193, 78)
        textSize = (barH * 0.3f).coerceIn(18f, 40f)
        isAntiAlias = true
    }
    val stamp = "$staffName • $status • ${Formatters.dateTime(System.currentTimeMillis())}"
    val geo = if (distance >= 0) "Shop Distance: ${distance.toInt()}m" else "BBF Photo-Verified"
    c.drawText(stamp, 20f, mutable.height - barH * 0.55f, txt)
    txt.color = Color.WHITE
    txt.textSize *= 0.85f
    c.drawText(geo, 20f, mutable.height - barH * 0.18f, txt)
    return mutable
}
