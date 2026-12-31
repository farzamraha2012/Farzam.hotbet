
package com.example.hotbetanalyzer

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

data class MotionEstimate(
    val sceneDxPx: Float,
    val sceneDyPx: Float,
    val confidence: Float,
    val trackedBlocks: Int
)

class RecoilAnalyzer {

    private data class Vector(
        val dx: Int,
        val dy: Int
    )

    companion object {
        private const val TARGET_WIDTH = 180
        private const val SEARCH_RADIUS = 6
        private const val PATCH_RADIUS = 2
        private const val GRID_STEP = 14
        private const val MIN_MATCHES = 6
    }

    fun analyze(
        previous: Bitmap,
        current: Bitmap
    ): MotionEstimate? {

        if (
            previous.isRecycled ||
            current.isRecycled ||
            previous.width != current.width ||
            previous.height != current.height
        ) {
            return null
        }

        val scale = min(
            1f,
            TARGET_WIDTH.toFloat() / previous.width
        )

        val width = maxOf(
            1,
            (previous.width * scale).roundToInt()
        )

        val height = maxOf(
            1,
            (previous.height * scale).roundToInt()
        )

        val oldSmall = Bitmap.createScaledBitmap(
            previous,
            width,
            height,
            true
        )

        val newSmall = Bitmap.createScaledBitmap(
            current,
            width,
            height,
            true
        )

        try {

            val oldGray = toGray(oldSmall)
            val newGray = toGray(newSmall)

            val vectors = findVectors(
                oldGray,
                newGray,
                width,
                height
            )

            if (vectors.size < MIN_MATCHES) {
                return null
            }

            val medianX = median(
                vectors.map { it.dx }
            )

            val medianY = median(
                vectors.map { it.dy }
            )

            val inliers = vectors.filter {
                abs(it.dx - medianX) <= 1.5f &&
                abs(it.dy - medianY) <= 1.5f
            }

            if (inliers.size < MIN_MATCHES) {
                return null
            }

            val finalX = median(
                inliers.map { it.dx }
            )

            val finalY = median(
                inliers.map { it.dy }
            )

            val confidence =
                (inliers.size.toFloat() / vectors.size)
                    .coerceIn(0f, 1f)

            val originalScale =
                previous.width.toFloat() / width

            return MotionEstimate(
                sceneDxPx = finalX * originalScale,
                sceneDyPx = finalY * originalScale,
                confidence = confidence,
                trackedBlocks = inliers.size
            )

        } finally {

            if (oldSmall !== previous &&
                oldSmall !== newSmall &&
                !oldSmall.isRecycled
            ) {
                oldSmall.recycle()
            }

            if (newSmall !== current &&
                newSmall !== oldSmall &&
                !newSmall.isRecycled
            ) {
                newSmall.recycle()
            }
        }
    }

    private fun toGray(bitmap: Bitmap): IntArray {

        val width = bitmap.width
        val height = bitmap.height

        val pixels = IntArray(width * height)

        bitmap.getPixels(
            pixels,
            0,
            width,
            0,
            0,
            width,
            height
        )

        return IntArray(pixels.size) { i ->

            val color = pixels[i]

            (
                Color.red(color) * 299 +
                Color.green(color) * 587 +
                Color.blue(color) * 114
            ) / 1000
        }
    }

    private fun findVectors(
        previous: IntArray,
        current: IntArray,
        width: Int,
        height: Int
    ): List<Vector> {

        val results = mutableListOf<Vector>()

        val margin =
            PATCH_RADIUS + SEARCH_RADIUS + 1

        val centerX = width / 2
        val centerY = height / 2

        val crosshairSize = min(
            12,
            min(width, height) / 10
        )

        val startX = (width * 0.15f)
            .toInt().coerceAtLeast(margin)

        val endX = (width * 0.85f)
            .toInt().coerceAtMost(width - margin - 1)

        val startY = (height * 0.20f)
            .toInt().coerceAtLeast(margin)

        val endY = (height * 0.80f)
            .toInt().coerceAtMost(height - margin - 1)

        for (y in startY..endY step GRID_STEP) {

            for (x in startX..endX step GRID_STEP) {

                // Avoid the central crosshair area.
                if (
                    abs(x - centerX) < crosshairSize &&
                    abs(y - centerY) < crosshairSize
                ) {
                    continue
                }

                if (!hasTexture(
                    previous,
                    width,
                    x,
                    y
                )) {
                    continue
                }

                val match = findBestMatch(
                    previous,
                    current,
                    width,
                    height,
                    x,
                    y
                )

                if (match != null) {
                    results.add(match)
                }
            }
        }

        return results
    }

    private fun hasTexture(
        pixels: IntArray,
        width: Int,
        centerX: Int,
        centerY: Int
    ): Boolean {

        var sum = 0
        var sumSquared = 0
        var count = 0

        for (
            dy in -PATCH_RADIUS..PATCH_RADIUS
        ) {
            for (
                dx in -PATCH_RADIUS..PATCH_RADIUS
            ) {

                val value = pixels[
                    (centerY + dy) * width +
                    centerX + dx
                ]

                sum += value
                sumSquared += value * value
                count++
            }
        }

        val variance =
            sumSquared.toDouble() / count -
            (sum.toDouble() / count).let {
                it * it
            }

        return variance > 18.0
    }

    private fun findBestMatch(
        previous: IntArray,
        current: IntArray,
        width: Int,
        height: Int,
        x: Int,
        y: Int
    ): Vector? {

        var bestCost = Int.MAX_VALUE
        var secondCost = Int.MAX_VALUE

        var bestDx = 0
        var bestDy = 0

        for (
            dy in -SEARCH_RADIUS..SEARCH_RADIUS
        ) {

            for (
                dx in -SEARCH_RADIUS..SEARCH_RADIUS
            ) {

                val newX = x + dx
                val newY = y + dy

                if (
                    newX < PATCH_RADIUS ||
                    newY < PATCH_RADIUS ||
                    newX >= width - PATCH_RADIUS ||
                    newY >= height - PATCH_RADIUS
                ) {
                    continue
                }

                var cost = 0

                for (
                    py in -PATCH_RADIUS..PATCH_RADIUS
                ) {

                    for (
                        px in -PATCH_RADIUS..PATCH_RADIUS
                    ) {

                        val oldValue = previous[
                            (y + py) * width +
                            x + px
                        ]

                        val newValue = current[
                            (newY + py) * width +
                            newX + px
                        ]

                        cost += abs(
                            oldValue - newValue
                        )
                    }
                }

                if (cost < bestCost) {

                    secondCost = bestCost
                    bestCost = cost

                    bestDx = dx
                    bestDy = dy

                } else if (cost < secondCost) {

                    secondCost = cost
                }
            }
        }

        val patchArea =
            (PATCH_RADIUS * 2 + 1).let {
                it * it
            }

        if (bestCost > patchArea * 55) {
            return null
        }

        // Reject ambiguous matches.
        if (
            secondCost != Int.MAX_VALUE &&
            bestCost >= secondCost * 0.98f
        ) {
            return null
        }

        return Vector(
            dx = bestDx,
            dy = bestDy
        )
    }

    private fun median(values: List<Int>): Float {

        if (values.isEmpty()) return 0f

        val sorted = values.sorted()
        val middle = sorted.size / 2

        return if (sorted.size % 2 == 1) {

            sorted[middle].toFloat()

        } else {

            (
                sorted[middle - 1] +
                sorted[middle]
            ) / 2f
        }
    }
}
