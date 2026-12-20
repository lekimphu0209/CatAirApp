package com.example.catair

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.support.common.FileUtil
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

/**
 * YOLOv8n object detector (TFLite).
 * Input : [1, 640, 640, 3] float32 normalized [0,1] (NHWC)
 * Output: [1, 84, 8400] or [1, 8400, 84] float32
 *         84 = cx, cy, w, h + 80 class scores (no objectness, ultralytics export)
 */
class YoloDetector(context: Context, modelPath: String = MODEL_PATH) : AutoCloseable {

    data class Detection(
        val cx: Float, val cy: Float, val w: Float, val h: Float, // normalized [0,1] xywh center format
        val classId: Int,
        val score: Float
    ) {
        fun iou(o: Detection): Float {
            val ax1 = cx - w / 2f; val ay1 = cy - h / 2f
            val ax2 = cx + w / 2f; val ay2 = cy + h / 2f
            val bx1 = o.cx - o.w / 2f; val by1 = o.cy - o.h / 2f
            val bx2 = o.cx + o.w / 2f; val by2 = o.cy + o.h / 2f
            val ix1 = max(ax1, bx1); val iy1 = max(ay1, by1)
            val ix2 = min(ax2, bx2); val iy2 = min(ay2, by2)
            val iw = max(0f, ix2 - ix1); val ih = max(0f, iy2 - iy1)
            val inter = iw * ih
            val ua = w * h + o.w * o.h - inter
            return if (ua <= 0f) 0f else inter / ua
        }
    }

    private val interpreter: Interpreter
    private val inputSize: Int

    init {
        val model = FileUtil.loadMappedFile(context, modelPath)
        val options = Interpreter.Options().apply {
            numThreads = Runtime.getRuntime().availableProcessors()
            setUseXNNPACK(true)
        }
        interpreter = Interpreter(model, options)
        inputSize = interpreter.getInputTensor(0).shape()[1] // usually 640
    }

    /** Run detection on a bitmap. Returns detections in normalized xywh-center coords, NMS applied. */
    fun detect(
        bitmap: Bitmap,
        scoreThreshold: Float = 0.25f,
        iouThreshold: Float = 0.45f,
        maxDetections: Int = 100
    ): List<Detection> {
        val scaled = Bitmap.createScaledBitmap(bitmap, inputSize, inputSize, true)
        val input = bitmapToBuffer(scaled)

        val outTensor = interpreter.getOutputTensor(0)
        val shape = outTensor.shape() // [1, 84, 8400] or [1, 8400, 84]
        val out = Array(1) { Array(shape[1]) { FloatArray(shape[2]) } }
        interpreter.run(input, out)

        val dets = parseOutput(out[0], shape, scoreThreshold)
        return nms(dets, iouThreshold).take(maxDetections)
    }

    private fun parseOutput(
        out: Array<FloatArray>,
        shape: IntArray,
        scoreThreshold: Float
    ): MutableList<Detection> {
        val result = mutableListOf<Detection>()
        // ultralytics tflite: [1, 84, 8400]; some exports transpose to [1, 8400, 84]
        val channelsFirst = shape[1] == 84 || shape[1] < shape[2]
        val numClasses: Int
        val numAnchors: Int

        if (channelsFirst) {
            numClasses = shape[1] - 4
            numAnchors = shape[2]
            for (a in 0 until numAnchors) {
                var bestClass = -1
                var bestScore = 0f
                for (c in 0 until numClasses) {
                    val s = out[4 + c][a]
                    if (s > bestScore) { bestScore = s; bestClass = c }
                }
                if (bestScore >= scoreThreshold) {
                    result.add(
                        Detection(
                            cx = out[0][a] / inputSize,
                            cy = out[1][a] / inputSize,
                            w = out[2][a] / inputSize,
                            h = out[3][a] / inputSize,
                            classId = bestClass,
                            score = bestScore
                        )
                    )
                }
            }
        } else {
            numClasses = shape[2] - 4
            numAnchors = shape[1]
            for (a in 0 until numAnchors) {
                val row = out[a]
                var bestClass = -1
                var bestScore = 0f
                for (c in 0 until numClasses) {
                    val s = row[4 + c]
                    if (s > bestScore) { bestScore = s; bestClass = c }
                }
                if (bestScore >= scoreThreshold) {
                    result.add(
                        Detection(
                            cx = row[0] / inputSize,
                            cy = row[1] / inputSize,
                            w = row[2] / inputSize,
                            h = row[3] / inputSize,
                            classId = bestClass,
                            score = bestScore
                        )
                    )
                }
            }
        }
        return result
    }

    private fun nms(dets: List<Detection>, iouThreshold: Float): List<Detection> {
        val sorted = dets.sortedByDescending { it.score }
        val keep = mutableListOf<Detection>()
        val suppressed = BooleanArray(sorted.size)
        for (i in sorted.indices) {
            if (suppressed[i]) continue
            val a = sorted[i]
            keep.add(a)
            for (j in i + 1 until sorted.size) {
                if (suppressed[j]) continue
                val b = sorted[j]
                if (a.classId == b.classId && a.iou(b) > iouThreshold) {
                    suppressed[j] = true
                }
            }
        }
        return keep
    }

    /** Draw detections on a copy of the bitmap. */
    fun drawDetections(bitmap: Bitmap, dets: List<Detection>): Bitmap {
        val out = bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val boxPaint = Paint().apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = Color.GREEN
        }
        val textPaint = Paint().apply {
            color = Color.YELLOW
            textSize = 32f
            style = Paint.Style.FILL
        }
        val w = out.width; val h = out.height
        for (d in dets) {
            val x1 = (d.cx - d.w / 2f) * w
            val y1 = (d.cy - d.h / 2f) * h
            val x2 = (d.cx + d.w / 2f) * w
            val y2 = (d.cy + d.h / 2f) * h
            boxPaint.color = COLORS[d.classId % COLORS.size]
            canvas.drawRect(x1, y1, x2, y2, boxPaint)
            val label = "${COCO_CLASSES.getOrElse(d.classId) { "cls" }} %.2f".format(d.score)
            canvas.drawText(label, x1, max(20f, y1 - 8f), textPaint)
        }
        return out
    }

    private fun bitmapToBuffer(bmp: Bitmap): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(4 * inputSize * inputSize * 3)
        buf.order(ByteOrder.nativeOrder())
        val px = IntArray(inputSize * inputSize)
        bmp.getPixels(px, 0, inputSize, 0, 0, inputSize, inputSize)
        for (p in px) {
            buf.putFloat(((p shr 16) and 0xFF) / 255f)
            buf.putFloat(((p shr 8) and 0xFF) / 255f)
            buf.putFloat((p and 0xFF) / 255f)
        }
        buf.rewind()
        return buf
    }

    override fun close() {
        interpreter.close()
    }

    companion object {
        const val MODEL_PATH = "yolov8n_fp32.tflite"

        val COLORS = intArrayOf(
            Color.GREEN, Color.RED, Color.BLUE, Color.YELLOW, Color.CYAN,
            Color.MAGENTA, Color.WHITE, Color.LTGRAY
        )

        val COCO_CLASSES = listOf(
            "person", "bicycle", "car", "motorcycle", "airplane", "bus", "train", "truck",
            "boat", "traffic light", "fire hydrant", "stop sign", "parking meter", "bench",
            "bird", "cat", "dog", "horse", "sheep", "cow", "elephant", "bear", "zebra",
            "giraffe", "backpack", "umbrella", "handbag", "tie", "suitcase", "frisbee",
            "skis", "snowboard", "sports ball", "kite", "baseball bat", "baseball glove",
            "skateboard", "surfboard", "tennis racket", "bottle", "wine glass", "cup",
            "fork", "knife", "spoon", "bowl", "banana", "apple", "sandwich", "orange",
            "broccoli", "carrot", "hot dog", "pizza", "donut", "cake", "chair", "couch",
            "potted plant", "bed", "dining table", "toilet", "tv", "laptop", "mouse",
            "remote", "keyboard", "cell phone", "microwave", "oven", "toaster", "sink",
            "refrigerator", "book", "clock", "vase", "scissors", "teddy bear", "hair drier",
            "toothbrush"
        )
    }
}
