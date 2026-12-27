package com.example.catair

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.gpu.CompatibilityList
import org.tensorflow.lite.gpu.GpuDelegate
import org.tensorflow.lite.support.common.FileUtil
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Wraps the Cat-AIR TFLite model.
 * Input : [1, 256, 256, 3] float32, normalized [0,1] (NHWC)
 * Output: [1, 256, 256, 3] float32, normalized [0,1]
 */
class ImageRestorer(
    context: Context,
    mode: Mode = Mode.CPU,
    private val tileSize: Int = TILE
) : AutoCloseable {

    enum class Mode { GPU_ONLY, GPU_CPU_FALLBACK, CPU }

    private var interpreter: Interpreter
    private var gpuDelegate: GpuDelegate? = null

    /** Which delegate ended up being used (for display). */
    val delegateUsed: String

    init {
        val model = FileUtil.loadMappedFile(context, MODEL_PATH)
        val compat = CompatibilityList()
        val options = Interpreter.Options()

        var used = "CPU (XNNPACK)"
        when (mode) {
            Mode.GPU_ONLY -> {
                gpuDelegate = GpuDelegate()
                options.addDelegate(gpuDelegate)
                used = "GPU only"
            }
            Mode.GPU_CPU_FALLBACK -> {
                if (compat.isDelegateSupportedOnThisDevice) {
                    // Default GpuDelegate options allow fallback to CPU for unsupported ops
                    gpuDelegate = GpuDelegate()
                    options.addDelegate(gpuDelegate)
                    used = "GPU + CPU fallback"
                }
            }
            Mode.CPU -> {
                options.setUseXNNPACK(true)
                options.numThreads = Runtime.getRuntime().availableProcessors()
            }
        }

        interpreter = Interpreter(model, options)
        delegateUsed = used
    }

    /** Restore a single tile. Input bitmap must be tileSize x tileSize. */
    fun restoreTile(tile: Bitmap): Bitmap {
        val input = bitmapToBuffer(tile)
        val output = Array(1) { Array(tileSize) { Array(tileSize) { FloatArray(3) } } }
        interpreter.run(input, output)
        return floatsToBitmap(output[0])
    }

    /** Restore a full image by tiling into tileSize x tileSize patches.
     *  Cancellation is cooperative: checked before each tile; a tile already
     *  inside the native interpreter cannot be interrupted. */
    fun restore(
        bitmap: Bitmap,
        onProgress: ((done: Int, total: Int) -> Unit)? = null,
        isCancelled: () -> Boolean = { false }
    ): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cols = (w + tileSize - 1) / tileSize
        val rows = (h + tileSize - 1) / tileSize
        val total = cols * rows
        var done = 0

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if (isCancelled()) throw CancellationException("restore cancelled")
                val x = c * tileSize
                val y = r * tileSize
                val tw = minOf(tileSize, w - x)
                val th = minOf(tileSize, h - y)

                // edge tile smaller than tileSize -> pad by scaling a square crop
                var tile = Bitmap.createBitmap(bitmap, x, y, tw, th)
                if (tw != tileSize || th != tileSize) {
                    tile = Bitmap.createScaledBitmap(tile, tileSize, tileSize, true)
                }

                var restored = restoreTile(tile)
                if (tw != tileSize || th != tileSize) {
                    restored = Bitmap.createScaledBitmap(restored, tw, th, true)
                }
                copyPixels(restored, result, x, y)

                done++
                onProgress?.invoke(done, total)
            }
        }
        return result
    }

    /** Warm-up + timed benchmark. Returns stats in ms.
     *  onProgress(done, total) covers warmup + measured runs so the UI can
     *  show live progress; isCancelled is checked before every inference. */
    fun benchmark(
        bitmap: Bitmap,
        warmup: Int = 5,
        runs: Int = 50,
        onProgress: ((done: Int, total: Int) -> Unit)? = null,
        isCancelled: () -> Boolean = { false }
    ): BenchResult {
        val tile = Bitmap.createScaledBitmap(bitmap, tileSize, tileSize, true)
        val input = bitmapToBuffer(tile)
        val output = Array(1) { Array(tileSize) { Array(tileSize) { FloatArray(3) } } }
        val total = warmup + runs
        var done = 0

        repeat(warmup) {
            if (isCancelled()) throw CancellationException("benchmark cancelled")
            interpreter.run(input, output)
            onProgress?.invoke(++done, total)
        }

        val times = DoubleArray(runs)
        for (i in 0 until runs) {
            if (isCancelled()) throw CancellationException("benchmark cancelled")
            val t0 = SystemClock.elapsedRealtimeNanos()
            interpreter.run(input, output)
            times[i] = (SystemClock.elapsedRealtimeNanos() - t0) / 1e6
            onProgress?.invoke(++done, total)
        }
        return BenchResult(
            meanMs = times.average(),
            minMs = times.min(),
            maxMs = times.max(),
            runs = runs,
            warmup = warmup,
            delegate = delegateUsed
        )
    }

    data class BenchResult(
        val meanMs: Double, val minMs: Double, val maxMs: Double,
        val runs: Int, val warmup: Int, val delegate: String
    ) {
        override fun toString() =
            "%s | tile %dx%d | %d khởi động + %d lần chạy\nTB %.1f ms | min %.1f | max %.1f"
                .format(delegate, TILE, TILE, warmup, runs, meanMs, minMs, maxMs)
    }

    private fun bitmapToBuffer(bmp: Bitmap): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(4 * tileSize * tileSize * 3)
        buf.order(ByteOrder.nativeOrder())
        val px = IntArray(tileSize * tileSize)
        bmp.getPixels(px, 0, tileSize, 0, 0, tileSize, tileSize)
        for (p in px) {
            buf.putFloat(((p shr 16) and 0xFF) / 255f)
            buf.putFloat(((p shr 8) and 0xFF) / 255f)
            buf.putFloat((p and 0xFF) / 255f)
        }
        buf.rewind()
        return buf
    }

    private fun floatsToBitmap(f: Array<Array<FloatArray>>): Bitmap {
        val px = IntArray(tileSize * tileSize)
        var i = 0
        for (y in 0 until tileSize) {
            for (x in 0 until tileSize) {
                val r = (f[y][x][0].coerceIn(0f, 1f) * 255f).toInt()
                val g = (f[y][x][1].coerceIn(0f, 1f) * 255f).toInt()
                val b = (f[y][x][2].coerceIn(0f, 1f) * 255f).toInt()
                px[i++] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(px, tileSize, tileSize, Bitmap.Config.ARGB_8888)
    }

    private fun copyPixels(src: Bitmap, dst: Bitmap, dx: Int, dy: Int) {
        val px = IntArray(src.width * src.height)
        src.getPixels(px, 0, src.width, 0, 0, src.width, src.height)
        dst.setPixels(px, 0, src.width, dx, dy, src.width, src.height)
    }

    override fun close() {
        interpreter.close()
        gpuDelegate?.close()
    }

    companion object {
        const val MODEL_PATH = "catair_fp32_256.tflite"
        const val TILE = 256
    }
}
