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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    var status by remember { mutableStateOf("Pick an image to restore") }
    var benchText by remember { mutableStateOf("") }
    var evalText by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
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
                status = "Model load failed: ${e.message}. Put catair_fp32_256.tflite into assets/"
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
        status = "Image loaded: ${inputBmp?.width}x${inputBmp?.height}"
    }

    // Optional clean (undegraded) reference image -> pseudo ground truth for mAP
    val cleanPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        cleanBmp = loadBitmap(context, uri)
        status = "Clean reference loaded: ${cleanBmp?.width}x${cleanBmp?.height}"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Cat-AIR Image Restoration", style = MaterialTheme.typography.headlineSmall)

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
            }, enabled = !busy) { Text("Pick image") }

            Button(
                enabled = !busy && inputBmp != null && restorer != null,
                onClick = {
                    val bmp = inputBmp ?: return@Button
                    val r = restorer ?: return@Button
                    busy = true
                    scope.launch {
                        outputBmp = withContext(Dispatchers.Default) {
                            r.restore(bmp) { d, t -> status = "Restoring tile $d/$t" }
                        }
                        status = "Done. Output ${outputBmp?.width}x${outputBmp?.height}"
                        busy = false
                    }
                }) { Text("Restore") }

            Button(
                enabled = !busy && inputBmp != null && restorer != null,
                onClick = {
                    val bmp = inputBmp ?: return@Button
                    val r = restorer ?: return@Button
                    busy = true
                    scope.launch {
                        val res = withContext(Dispatchers.Default) {
                            r.benchmark(bmp, warmup = 5, runs = 50)
                        }
                        benchText = res.toString()
                        busy = false
                    }
                }) { Text("Benchmark") }
        }

        // Save + YOLO evaluation row
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = !busy && outputBmp != null,
                onClick = {
                    val out = outputBmp ?: return@Button
                    val saved = saveBitmapToGallery(context, out, "catair_restored_${System.currentTimeMillis()}.png")
                    status = if (saved) "Restored image saved to gallery" else "Save failed"
                }) { Text("Save output") }

            Button(onClick = {
                cleanPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }, enabled = !busy) { Text(if (cleanBmp == null) "Pick clean ref" else "Clean ref OK") }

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
                        status = "YOLO evaluation done"
                        busy = false
                    }
                }) { Text("Evaluate mAP") }
        }

        if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        Text(status)
        if (benchText.isNotEmpty()) {
            Card { Text(benchText, modifier = Modifier.padding(12.dp)) }
        }
        if (evalText.isNotEmpty()) {
            Card { Text(evalText, modifier = Modifier.padding(12.dp)) }
        }

        inputBmp?.let {
            Text("Input", style = MaterialTheme.typography.titleMedium)
            Image(it.asImageBitmap(), null, modifier = Modifier.fillMaxWidth())
        }
        inputDetBmp?.let {
            Text("YOLO on input", style = MaterialTheme.typography.titleMedium)
            Image(it.asImageBitmap(), null, modifier = Modifier.fillMaxWidth())
        }
        outputBmp?.let {
            Text("Restored", style = MaterialTheme.typography.titleMedium)
            Image(it.asImageBitmap(), null, modifier = Modifier.fillMaxWidth())
        }
        outputDetBmp?.let {
            Text("YOLO on restored", style = MaterialTheme.typography.titleMedium)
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
        return Triple("YOLO load failed: ${e.message}. Put ${YoloDetector.MODEL_PATH} into assets/", null, null)
    }
    onDetector(detector)

    val detInput = detector.detect(input)
    val inputBoxes = detector.drawDetections(input, detInput)
    val sb = StringBuilder()

    val gt = clean?.let { detector.detect(it, scoreThreshold = 0.25f) }
    if (clean != null && gt.isNullOrEmpty()) {
        sb.append("No objects in clean reference, cannot compute mAP.\n\n")
    }

    if (!gt.isNullOrEmpty()) {
        sb.append("== Degraded input ==\n")
        sb.append(MapEvaluator.evaluate(detInput, gt).toString()).append("\n\n")
    } else {
        val conf = if (detInput.isEmpty()) 0f else detInput.map { it.score }.average().toFloat()
        sb.append("Degraded input: ${detInput.size} objects (mean conf %.2f)\n".format(conf))
        sb.append("Tip: pick clean reference image to compute mAP.\n\n")
    }

    var restoredBoxes: Bitmap? = null
    if (restored != null) {
        val detRestored = detector.detect(restored)
        restoredBoxes = detector.drawDetections(restored, detRestored)
        if (!gt.isNullOrEmpty()) {
            sb.append("== Restored output ==\n")
            sb.append(MapEvaluator.evaluate(detRestored, gt).toString())
        } else {
            val conf = if (detRestored.isEmpty()) 0f else detRestored.map { it.score }.average().toFloat()
            sb.append("Restored output: ${detRestored.size} objects (mean conf %.2f)".format(conf))
        }
    } else {
        sb.append("(restore the image first to compare before/after)")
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
