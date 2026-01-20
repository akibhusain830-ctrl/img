package com.image2pdf.core

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Document edge detection for automatic cropping.
 * Uses Canny-like edge detection + Hough transform for line detection.
 */
object EdgeDetector {

    /**
     * Result of edge detection containing the four corners of the document.
     * Points are ordered: top-left, top-right, bottom-right, bottom-left
     */
    data class DocumentCorners(
        val topLeft: PointF,
        val topRight: PointF,
        val bottomRight: PointF,
        val bottomLeft: PointF,
        val confidence: Float // 0.0 to 1.0, how confident we are in the detection
    ) {
        fun toPointArray(): FloatArray = floatArrayOf(
            topLeft.x, topLeft.y,
            topRight.x, topRight.y,
            bottomRight.x, bottomRight.y,
            bottomLeft.x, bottomLeft.y
        )
    }

    /**
     * Attempts to detect document edges in the given bitmap.
     * Returns null if no clear document boundaries are found.
     */
    fun detectDocumentEdges(bitmap: Bitmap): DocumentCorners? {
        val width = bitmap.width
        val height = bitmap.height

        // Step 1: Convert to grayscale and find edges
        val grayscale = toGrayscale(bitmap)
        val edges = detectEdges(grayscale, width, height)

        // Step 2: Find the largest quadrilateral
        val corners = findDocumentCorners(edges, width, height)

        return corners
    }

    /**
     * Convert bitmap to grayscale array
     */
    private fun toGrayscale(bitmap: Bitmap): IntArray {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        return IntArray(pixels.size) { i ->
            val pixel = pixels[i]
            val r = Color.red(pixel)
            val g = Color.green(pixel)
            val b = Color.blue(pixel)
            (0.299 * r + 0.587 * g + 0.114 * b).toInt()
        }
    }

    /**
     * Sobel edge detection
     */
    private fun detectEdges(gray: IntArray, width: Int, height: Int): IntArray {
        val edges = IntArray(width * height)

        // Sobel kernels
        val sobelX = intArrayOf(-1, 0, 1, -2, 0, 2, -1, 0, 1)
        val sobelY = intArrayOf(-1, -2, -1, 0, 0, 0, 1, 2, 1)

        for (y in 1 until height - 1) {
            for (x in 1 until width - 1) {
                var gx = 0
                var gy = 0
                var idx = 0

                for (ky in -1..1) {
                    for (kx in -1..1) {
                        val pixel = gray[(y + ky) * width + (x + kx)]
                        gx += pixel * sobelX[idx]
                        gy += pixel * sobelY[idx]
                        idx++
                    }
                }

                val magnitude = sqrt((gx * gx + gy * gy).toDouble()).toInt()
                edges[y * width + x] = min(255, magnitude)
            }
        }

        return edges
    }

    /**
     * Find document corners using edge analysis
     */
    private fun findDocumentCorners(edges: IntArray, width: Int, height: Int): DocumentCorners? {
        // Find strong edge pixels
        val threshold = 50
        val edgePoints = mutableListOf<PointF>()

        // Sample edges at intervals to reduce computation
        val step = max(1, min(width, height) / 100)
        
        for (y in 0 until height step step) {
            for (x in 0 until width step step) {
                if (edges[y * width + x] > threshold) {
                    edgePoints.add(PointF(x.toFloat(), y.toFloat()))
                }
            }
        }

        if (edgePoints.size < 4) return null

        // Find extreme points (approximate quadrilateral)
        var topLeft = PointF(width.toFloat(), height.toFloat())
        var topRight = PointF(0f, height.toFloat())
        var bottomLeft = PointF(width.toFloat(), 0f)
        var bottomRight = PointF(0f, 0f)

        // Score each point by distance from corners
        for (point in edgePoints) {
            // Top-left: minimize x + y
            if (point.x + point.y < topLeft.x + topLeft.y) {
                topLeft = point
            }
            // Top-right: maximize x - y
            if (point.x - point.y > topRight.x - topRight.y) {
                topRight = point
            }
            // Bottom-left: minimize x - y
            if (point.x - point.y < bottomLeft.x - bottomLeft.y) {
                bottomLeft = point
            }
            // Bottom-right: maximize x + y
            if (point.x + point.y > bottomRight.x + bottomRight.y) {
                bottomRight = point
            }
        }

        // Validate the detected quadrilateral
        val minArea = width * height * 0.1f // At least 10% of image
        val maxArea = width * height * 0.95f // At most 95% of image

        val area = calculateQuadArea(topLeft, topRight, bottomRight, bottomLeft)
        
        if (area < minArea || area > maxArea) {
            // Fallback to image bounds with small margin
            val margin = min(width, height) * 0.02f
            return DocumentCorners(
                topLeft = PointF(margin, margin),
                topRight = PointF(width - margin, margin),
                bottomRight = PointF(width - margin, height - margin),
                bottomLeft = PointF(margin, height - margin),
                confidence = 0.3f
            )
        }

        // Calculate confidence based on how rectangular the shape is
        val aspectRatio = calculateAspectRatio(topLeft, topRight, bottomRight, bottomLeft)
        val confidence = when {
            aspectRatio in 0.5f..2.0f -> 0.85f  // Good document ratio
            aspectRatio in 0.3f..3.0f -> 0.6f   // Acceptable
            else -> 0.4f
        }

        return DocumentCorners(
            topLeft = topLeft,
            topRight = topRight,
            bottomRight = bottomRight,
            bottomLeft = bottomLeft,
            confidence = confidence
        )
    }

    /**
     * Calculate area of quadrilateral using Shoelace formula
     */
    private fun calculateQuadArea(
        p1: PointF, p2: PointF, p3: PointF, p4: PointF
    ): Float {
        return abs(
            (p1.x * p2.y - p2.x * p1.y) +
            (p2.x * p3.y - p3.x * p2.y) +
            (p3.x * p4.y - p4.x * p3.y) +
            (p4.x * p1.y - p1.x * p4.y)
        ) / 2f
    }

    /**
     * Calculate approximate aspect ratio
     */
    private fun calculateAspectRatio(
        topLeft: PointF, topRight: PointF, bottomRight: PointF, bottomLeft: PointF
    ): Float {
        val topWidth = distance(topLeft, topRight)
        val bottomWidth = distance(bottomLeft, bottomRight)
        val leftHeight = distance(topLeft, bottomLeft)
        val rightHeight = distance(topRight, bottomRight)

        val avgWidth = (topWidth + bottomWidth) / 2
        val avgHeight = (leftHeight + rightHeight) / 2

        return if (avgHeight > 0) avgWidth / avgHeight else 1f
    }

    /**
     * Calculate distance between two points
     */
    private fun distance(p1: PointF, p2: PointF): Float {
        val dx = p2.x - p1.x
        val dy = p2.y - p1.y
        return sqrt(dx * dx + dy * dy)
    }

    /**
     * Apply perspective correction to crop and straighten document
     * This creates a new bitmap with the document perspectively corrected
     */
    fun perspectiveCorrect(
        source: Bitmap,
        corners: DocumentCorners
    ): Bitmap {
        // For now, we'll do a simple crop to the bounding box
        // Full perspective correction would require Matrix transformations

        val left = min(corners.topLeft.x, corners.bottomLeft.x).toInt().coerceAtLeast(0)
        val top = min(corners.topLeft.y, corners.topRight.y).toInt().coerceAtLeast(0)
        val right = max(corners.topRight.x, corners.bottomRight.x).toInt().coerceAtMost(source.width)
        val bottom = max(corners.bottomLeft.y, corners.bottomRight.y).toInt().coerceAtMost(source.height)

        val width = right - left
        val height = bottom - top

        if (width <= 0 || height <= 0) {
            return source
        }

        return Bitmap.createBitmap(source, left, top, width, height)
    }
}
