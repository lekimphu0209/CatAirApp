package com.example.catair

/**
 * mAP@0.5 evaluator: compares predicted detections against ground-truth boxes
 * (or pseudo-ground-truth derived from a clean reference image).
 *
 * AP per class = 101-point interpolated precision-recall AUC (COCO style).
 * mAP = mean of AP across classes present in ground truth.
 */
object MapEvaluator {

    data class EvalResult(
        val map50: Double,
        val perClassAp: Map<Int, Double>,
        val gtCount: Int,
        val detCount: Int
    ) {
        override fun toString(): String {
            val cls = perClassAp.entries
                .sortedByDescending { it.value }
                .take(5)
                .joinToString("\n") { (id, ap) ->
                    "  ${YoloDetector.COCO_CLASSES.getOrElse(id) { "cls$id" }}: AP=%.3f".format(ap)
                }
            return "mAP@50 = %.3f  (tham chiếu: %d box, phát hiện: %d)\n%s".format(map50, gtCount, detCount, cls)
        }
    }

    fun evaluate(
        predictions: List<YoloDetector.Detection>,
        groundTruth: List<YoloDetector.Detection>,
        iouThreshold: Float = 0.5f
    ): EvalResult {
        val gtByClass = groundTruth.groupBy { it.classId }
        val perClassAp = mutableMapOf<Int, Double>()

        for ((classId, gts) in gtByClass) {
            val preds = predictions.filter { it.classId == classId }.sortedByDescending { it.score }
            perClassAp[classId] = averagePrecision(preds, gts, iouThreshold)
        }

        val map50 = if (perClassAp.isEmpty()) 0.0 else perClassAp.values.average()
        return EvalResult(
            map50 = map50,
            perClassAp = perClassAp,
            gtCount = groundTruth.size,
            detCount = predictions.size
        )
    }

    /** 101-point interpolated AP for one class. */
    private fun averagePrecision(
        preds: List<YoloDetector.Detection>, // sorted desc by score
        gts: List<YoloDetector.Detection>,
        iouThreshold: Float
    ): Double {
        if (gts.isEmpty()) return 0.0
        if (preds.isEmpty()) return 0.0

        val matched = BooleanArray(gts.size)
        val tp = DoubleArray(preds.size)
        val fp = DoubleArray(preds.size)

        for ((i, pred) in preds.withIndex()) {
            var bestIou = 0f
            var bestGt = -1
            for ((j, gt) in gts.withIndex()) {
                val iou = pred.iou(gt)
                if (iou > bestIou) { bestIou = iou; bestGt = j }
            }
            if (bestIou >= iouThreshold && bestGt >= 0 && !matched[bestGt]) {
                matched[bestGt] = true
                tp[i] = 1.0
            } else {
                fp[i] = 1.0
            }
        }

        // cumulative precision/recall curve
        var cumTp = 0.0
        var cumFp = 0.0
        val precisions = DoubleArray(preds.size)
        val recalls = DoubleArray(preds.size)
        for (i in preds.indices) {
            cumTp += tp[i]
            cumFp += fp[i]
            precisions[i] = cumTp / (cumTp + cumFp)
            recalls[i] = cumTp / gts.size
        }

        // 101-point interpolation: max precision for recall >= r
        var ap = 0.0
        for (k in 0..100) {
            val r = k / 100.0
            var maxPrec = 0.0
            for (i in preds.indices) {
                if (recalls[i] >= r && precisions[i] > maxPrec) {
                    maxPrec = precisions[i]
                }
            }
            ap += maxPrec
        }
        return ap / 101.0
    }
}
