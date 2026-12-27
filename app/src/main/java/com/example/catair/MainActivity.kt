package com.example.catair

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { RestoreScreen() } }
    }
}

@Composable
fun RestoreScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var inputBmp by remember { mutableStateOf<Bitmap?>(null) }
    var outputBmp by remember { mutableStateOf<Bitmap?>(null) }
    var cleanBmp by remember { mutableStateOf<Bitmap?>(null) }
    var inputDetBmp by remember { mutableStateOf<Bitmap?>(null) }
    var outputDetBmp by remember { mutableStateOf<Bitmap?>(null) }
    var status by remember { mutableStateOf("Chọn ảnh để khôi phục") }
    var benchText by remember { mutableStateOf("") }
    var evalText by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val cancelFlag = remember { AtomicBoolean(false) }
    var mode by remember { mutableStateOf(ImageRestorer.Mode.CPU) }
    var restorer by remember { mutableStateOf<ImageRestorer?>(null) }
    var detector by remember { mutableStateOf<YoloDetector?>(null) }

    // Recreate interpreter when mode changes
    LaunchedEffect(mode) {
        withContext(Dispatchers.IO) {
            restorer?.close()
            restorer = try {
                ImageRestorer(context, mode)
            } catch (e: Exception) {
                status = "Tải model thất bại: ${e.message}. Hãy đặt ${ImageRestorer.MODEL_PATH} vào assets/"
                null
            }
        }
    }
    DisposableEffect(Unit) { onDispose { restorer?.close(); detector?.close() } }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        inputBmp = loadBitmap(context, uri)
        outputBmp = null
        inputDetBmp = null
        outputDetBmp = null
        evalText = ""
        status = "Đã tải ảnh: ${inputBmp?.width}x${inputBmp?.height}"
    }

    // Optional clean (undegraded) reference image -> pseudo ground truth for mAP
    val cleanPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        cleanBmp = loadBitmap(context, uri)
        status = "Đã tải ảnh gốc tham chiếu: ${cleanBmp?.width}x${cleanBmp?.height}"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Khôi phục ảnh Cat-AIR", style = MaterialTheme.typography.headlineSmall)

        // Delegate mode selector
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                ImageRestorer.Mode.CPU to "CPU",
                ImageRestorer.Mode.GPU_CPU_FALLBACK to "GPU+CPU",
                ImageRestorer.Mode.GPU_ONLY to "GPU"
            ).forEach { (m, label) ->
                FilterChip(
                    selected = mode == m,
                    onClick = { mode = m },
                    label = { Text(label) }
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }, enabled = !busy) { Text("Chọn ảnh") }

            Button(
                enabled = !busy && inputBmp != null && restorer != null,
                onClick = {
                    val bmp = inputBmp ?: return@Button
                    val r = restorer ?: return@Button
                    busy = true
                    cancelFlag.set(false)
                    val t0 = System.nanoTime()
                    scope.launch {
                        try {
                            outputBmp = withContext(Dispatchers.Default) {
                                r.restore(
                                    bmp,
                                    onProgress = { d, t ->
                                        val elapsed = (System.nanoTime() - t0) / 1_000_000_000
                                        status = "Đang khôi phục tile $d/$t — đã chạy ${elapsed}s"
                                    },
                                    isCancelled = { cancelFlag.get() }
                                )
                            }
                            val total = (System.nanoTime() - t0) / 1_000_000_000
                            status = "Hoàn tất trong ${total}s. Ảnh đầu ra ${outputBmp?.width}x${outputBmp?.height}"
                        } catch (e: CancellationException) {
                            outputBmp = null
                            status = "Đã hủy khôi phục"
                        } catch (e: Exception) {
                            status = "Lỗi khôi phục: ${e.message}"
                        }
                        busy = false
                    }
                }) { Text("Khôi phục") }

            Button(
                enabled = !busy && inputBmp != null && restorer != null,
                onClick = {
                    val bmp = inputBmp ?: return@Button
                    val r = restorer ?: return@Button
                    busy = true
                    cancelFlag.set(false)
                    benchText = ""
                    scope.launch {
                        try {
                            val res = withContext(Dispatchers.Default) {
                                r.benchmark(
                                    bmp,
                                    warmup = 5,
                                    runs = 50,
                                    onProgress = { d, t ->
                                        status = "Đang đo hiệu năng $d/$t lần chạy (${r.delegateUsed})"
                                    },
                                    isCancelled = { cancelFlag.get() }
                                )
                            }
                            benchText = res.toString()
                            status = "Đo hiệu năng hoàn tất"
                        } catch (e: CancellationException) {
                            status = "Đã hủy đo hiệu năng"
                        } catch (e: Exception) {
                            status = "Lỗi đo hiệu năng: ${e.message}"
                        }
                        busy = false
                    }
                }) { Text("Đo hiệu năng") }
        }

        // Save + YOLO evaluation row
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = !busy && outputBmp != null,
                onClick = {
                    val out = outputBmp ?: return@Button
                    val saved = saveBitmapToGallery(context, out, "catair_restored_${System.currentTimeMillis()}.png")
                    status = if (saved) "Đã lưu ảnh khôi phục vào thư viện" else "Lưu thất bại"
                }) { Text("Lưu kết quả") }

            Button(onClick = {
                cleanPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }, enabled = !busy) { Text(if (cleanBmp == null) "Chọn ảnh gốc" else "Ảnh gốc OK") }

            Button(
                enabled = !busy && inputBmp != null,
                onClick = {
                    val bmp = inputBmp ?: return@Button
                    busy = true
                    scope.launch {
                        val result = withContext(Dispatchers.Default) {
                            evaluateWithYolo(context, bmp, outputBmp, cleanBmp) { det ->
                                detector = det
                            }
                        }
                        evalText = result.first
                        inputDetBmp = result.second
                        outputDetBmp = result.third
                        status = "Đánh giá YOLO hoàn tất"
                        busy = false
                    }
                }) { Text("Đánh giá mAP") }
        }

        if (busy) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LinearProgressIndicator(modifier = Modifier.weight(1f))
                OutlinedButton(onClick = {
                    cancelFlag.set(true)
                    status = "Đang hủy — chờ inference hiện tại kết thúc..."
                }) { Text("Hủy") }
            }
        }
        Text(status)
        if (benchText.isNotEmpty()) {
            Card { Text(benchText, modifier = Modifier.padding(12.dp)) }
        }
        if (evalText.isNotEmpty()) {
            Card { Text(evalText, modifier = Modifier.padding(12.dp)) }
        }

        inputBmp?.let {
            Text("Ảnh đầu vào", style = MaterialTheme.typography.titleMedium)
            Image(it.asImageBitmap(), null, modifier = Modifier.fillMaxWidth())
        }
        inputDetBmp?.let {
            Text("YOLO trên ảnh đầu vào", style = MaterialTheme.typography.titleMedium)
            Image(it.asImageBitmap(), null, modifier = Modifier.fillMaxWidth())
        }
        outputBmp?.let {
            Text("Ảnh đã khôi phục", style = MaterialTheme.typography.titleMedium)
            Image(it.asImageBitmap(), null, modifier = Modifier.fillMaxWidth())
        }
        outputDetBmp?.let {
            Text("YOLO trên ảnh khôi phục", style = MaterialTheme.typography.titleMedium)
            Image(it.asImageBitmap(), null, modifier = Modifier.fillMaxWidth())
        }
    }
}

/**
 * Run YOLO detection on the degraded input and (if present) the restored output.
 * If a clean reference image is provided, its detections act as pseudo ground truth
 * and mAP@50 is computed for both degraded and restored images.
 * Returns Triple(evalText, inputWithBoxes, restoredWithBoxes).
 */
private fun evaluateWithYolo(
    context: android.content.Context,
    input: Bitmap,
    restored: Bitmap?,
    clean: Bitmap?,
    onDetector: (YoloDetector?) -> Unit
): Triple<String, Bitmap?, Bitmap?> {
    val detector = try {
        YoloDetector(context)
    } catch (e: Exception) {
        return Triple("Tải YOLO thất bại: ${e.message}. Hãy đặt ${YoloDetector.MODEL_PATH} vào assets/", null, null)
    }
    onDetector(detector)

    val detInput = detector.detect(input)
    val inputBoxes = detector.drawDetections(input, detInput)
    val sb = StringBuilder()

    val gt = clean?.let { detector.detect(it, scoreThreshold = 0.25f) }
    if (clean != null && gt.isNullOrEmpty()) {
        sb.append("Không có đối tượng nào trong ảnh gốc, không thể tính mAP.\n\n")
    }

    if (!gt.isNullOrEmpty()) {
        sb.append("== Ảnh đầu vào (nhiễu) ==\n")
        sb.append(MapEvaluator.evaluate(detInput, gt).toString()).append("\n\n")
    } else {
        val conf = if (detInput.isEmpty()) 0f else detInput.map { it.score }.average().toFloat()
        sb.append("Ảnh đầu vào: ${detInput.size} đối tượng (conf TB %.2f)\n".format(conf))
        sb.append("Gợi ý: chọn ảnh gốc tham chiếu để tính mAP.\n\n")
    }

    var restoredBoxes: Bitmap? = null
    if (restored != null) {
        val detRestored = detector.detect(restored)
        restoredBoxes = detector.drawDetections(restored, detRestored)
        if (!gt.isNullOrEmpty()) {
            sb.append("== Ảnh đã khôi phục ==\n")
            sb.append(MapEvaluator.evaluate(detRestored, gt).toString())
        } else {
            val conf = if (detRestored.isEmpty()) 0f else detRestored.map { it.score }.average().toFloat()
            sb.append("Ảnh khôi phục: ${detRestored.size} đối tượng (conf TB %.2f)".format(conf))
        }
    } else {
        sb.append("(hãy khôi phục ảnh trước để so sánh trước/sau)")
    }

    return Triple(sb.toString(), inputBoxes, restoredBoxes)
}

/** Save bitmap to gallery via MediaStore (no permission needed on API 29+). */
private fun saveBitmapToGallery(context: android.content.Context, bmp: Bitmap, filename: String): Boolean = try {
    val values = android.content.ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, filename)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/CatAIR")
    }
    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
    var ok = false
    uri?.let {
        context.contentResolver.openOutputStream(it)?.use { stream ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, stream)
        }
        ok = true
    }
    ok
} catch (e: Exception) {
    false
}

private fun loadBitmap(context: android.content.Context, uri: Uri): Bitmap? = try {
    val bmp = if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri))
    } else {
        @Suppress("DEPRECATION")
        MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
    }
    bmp.copy(Bitmap.Config.ARGB_8888, false)
} catch (e: Exception) {
    null
}
