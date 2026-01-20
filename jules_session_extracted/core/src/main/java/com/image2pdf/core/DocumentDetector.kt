package com.image2pdf.core

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Document detection using edge detection and contour analysis.
 * Minimal native implementation without full OpenCV SDK.
 * Optimized for speed and low memory usage.
 */
object DocumentDetector {

    /**
     * Represents the four corners of a detected document.
     */
    data class DocumentCorners(
        val topLeft: Point,
        val topRight: Point,
        val bottomRight: Point,
        val bottomLeft: Point
    ) {
        fun toFloatArray(): FloatArray = floatArrayOf(
            topLeft.x, topLeft.y,
            topRight.x, topRight.y,
            bottomRight.x, bottomRight.y,
            bottomLeft.x, bottomLeft.y
        )

        companion object {
            fun fromFloatArray(arr: FloatArray): DocumentCorners {
                require(arr.size == 8) { "Array must have 8 elements" }
                return DocumentCorners(
                    topLeft = Point(arr[0], arr[1]),
                    topRight = Point(arr[2], arr[3]),
                    bottomRight = Point(arr[4], arr[5]),
                    bottomLeft = Point(arr[6], arr[7])
                )
            }
        }
    }

    data class Point(val x: Float, val y: Float) {
        fun distanceTo(other: Point): Float {
            val dx = x - other.x
            val dy = y - other.y
            return sqrt(dx * dx + dy * dy)
        }
    }

    /**
     * Detects document edges in a bitmap.
     * Uses Sobel edge detection and contour finding.
     * 
     * @param bitmap Input image
     * @param downsampleFactor Factor to downsample for faster processing (default 4)
     * @return Detected corners or null if no document found
     */
    fun detectDocument(bitmap: Bitmap, downsampleFactor: Int = 4): DocumentCorners? {
        // Downsample for faster processing
        val scaledWidth = bitmap.width / downsampleFactor
        val scaledHeight = bitmap.height / downsampleFactor
        val scaled = Bitmap.createScaledBitmap(bitmap, scaledWidth, scaledHeight, true)
        
        try {
            // Convert to grayscale
            val grayscale = toGrayscale(scaled)
            
            // Apply Gaussian blur
            val blurred = gaussianBlur(grayscale, scaledWidth, scaledHeight)
            
            // Edge detection using Sobel
            val edges = sobelEdgeDetection(blurred, scaledWidth, scaledHeight)
            
            // Find contours and detect quadrilateral
            val corners = findLargestQuadrilateral(edges, scaledWidth, scaledHeight)
            
            // Scale corners back to original size
            return corners?.let {
                DocumentCorners(
                    topLeft = Point(it.topLeft.x * downsampleFactor, it.topLeft.y * downsampleFactor),
                    topRight = Point(it.topRight.x * downsampleFactor, it.topRight.y * downsampleFactor),
                    bottomRight = Point(it.bottomRight.x * downsampleFactor, it.bottomRight.y * downsampleFactor),
                    bottomLeft = Point(it.bottomLeft.x * downsampleFactor, it.bottomLeft.y * downsampleFactor)
                )
            }
        } finally {
            if (scaled != bitmap) {
                scaled.recycle()
            }
        }
    }

    private fun toGrayscale(bitmap: Bitmap): IntArray {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        
        return IntArray(pixels.size) { i ->
            val pixel = pixels[i]
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            // Luminosity method: 0.299 * R + 0.587 * G + 0.114 * B
            // Using integer approximation: (77 * R + 150 * G + 29 * B) >> 8
            ((77 * r + 150 * g + 29 * b) shr 8)
        }
    }

    private fun gaussianBlur(input: IntArray, width: Int, height: Int): IntArray {
        // Separable 3x3 Gaussian kernel: [1, 2, 1] / 4
        // Applied horizontally then vertically. O(2K) instead of O(K^2).
        
        val temp = IntArray(input.size)
        val output = IntArray(input.size)
        
        // Horizontal pass
        for (y in 0 until height) {
            val rowOffset = y * width
            // Handle edges by copying
            temp[rowOffset] = input[rowOffset]
            temp[rowOffset + width - 1] = input[rowOffset + width - 1]
            
            for (x in 1 until width - 1) {
                val idx = rowOffset + x
                // Kernel: 1*left + 2*center + 1*right
                val sum = input[idx - 1] + (input[idx] shl 1) + input[idx + 1]
                temp[idx] = sum shr 2 // Divide by 4
            }
        }
        
        // Vertical pass
        for (x in 0 until width) {
            // Handle edges by copying
            output[x] = temp[x]
            output[(height - 1) * width + x] = temp[(height - 1) * width + x]
            
            for (y in 1 until height - 1) {
                val idx = y * width + x
                // Kernel: 1*top + 2*center + 1*bottom
                val sum = temp[idx - width] + (temp[idx] shl 1) + temp[idx + width]
                output[idx] = sum shr 2 // Divide by 4
            }
        }
        
        return output
    }

    private fun sobelEdgeDetection(input: IntArray, width: Int, height: Int): IntArray {
        // Sobel kernels are separable too, but implementing directly is fine for 3x3.
        // Gx = [-1, 0, 1; -2, 0, 2; -1, 0, 1]
        // Gy = [-1, -2, -1; 0, 0, 0; 1, 2, 1]
        
        val output = IntArray(input.size)
        
        // Skip borders
        for (y in 1 until height - 1) {
            val rowOffset = y * width
            val topRow = rowOffset - width
            val bottomRow = rowOffset + width
            
            for (x in 1 until width - 1) {
                // Gx
                // -1 * tl + 1 * tr
                // -2 * l  + 2 * r
                // -1 * bl + 1 * br
                val gx = -input[topRow + x - 1] + input[topRow + x + 1] -
                         (input[rowOffset + x - 1] shl 1) + (input[rowOffset + x + 1] shl 1) -
                         input[bottomRow + x - 1] + input[bottomRow + x + 1]
                
                // Gy
                // -1 * tl - 2 * t - 1 * tr
                // 1 * bl + 2 * b + 1 * br
                val gy = -input[topRow + x - 1] - (input[topRow + x] shl 1) - input[topRow + x + 1] +
                         input[bottomRow + x - 1] + (input[bottomRow + x] shl 1) + input[bottomRow + x + 1]
                
                val magnitude = sqrt((gx * gx + gy * gy).toDouble()).toInt()
                output[rowOffset + x] = magnitude.coerceAtMost(255)
            }
        }
        
        return output
    }

    private fun findLargestQuadrilateral(edges: IntArray, width: Int, height: Int): DocumentCorners? {
        // Threshold edges to binary
        val average = edges.average()
        val threshold = (average * 1.5).toInt()
        
        // Find edge points
        // Pre-allocate assuming ~5% of pixels might be edges
        val edgePoints = ArrayList<Point>(width * height / 20)
        
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                if (edges[rowOffset + x] > threshold) {
                    edgePoints.add(Point(x.toFloat(), y.toFloat()))
                }
            }
        }
        
        if (edgePoints.size < 100) return null // Not enough edges
        
        // Find convex hull and approximate to quadrilateral
        val hull = convexHull(edgePoints)
        if (hull.size < 4) return null
        
        // Find 4 corners from hull
        val corners = findQuadFromHull(hull, width.toFloat(), height.toFloat())
        
        return corners
    }

    private fun convexHull(points: List<Point>): List<Point> {
        if (points.size < 3) return points
        
        val sorted = points.sortedWith(compareBy({ it.x }, { it.y }))
        val lower = mutableListOf<Point>()
        val upper = mutableListOf<Point>()
        
        for (p in sorted) {
            while (lower.size >= 2 && cross(lower[lower.size - 2], lower[lower.size - 1], p) <= 0) {
                lower.removeAt(lower.size - 1)
            }
            lower.add(p)
        }
        
        for (p in sorted.reversed()) {
            while (upper.size >= 2 && cross(upper[upper.size - 2], upper[upper.size - 1], p) <= 0) {
                upper.removeAt(upper.size - 1)
            }
            upper.add(p)
        }
        
        lower.removeAt(lower.size - 1)
        upper.removeAt(upper.size - 1)
        
        return lower + upper
    }

    private fun cross(o: Point, a: Point, b: Point): Float {
        return (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)
    }

    private fun findQuadFromHull(hull: List<Point>, width: Float, height: Float): DocumentCorners? {
        if (hull.size < 4) return null
        
        // Find corner candidates based on position
        val center = Point(width / 2, height / 2)
        
        var topLeft: Point? = null
        var topRight: Point? = null
        var bottomLeft: Point? = null
        var bottomRight: Point? = null
        
        for (point in hull) {
            val isTop = point.y < center.y
            val isLeft = point.x < center.x
            
            when {
                isTop && isLeft -> {
                    if (topLeft == null || point.distanceTo(Point(0f, 0f)) < topLeft!!.distanceTo(Point(0f, 0f))) {
                        topLeft = point
                    }
                }
                isTop && !isLeft -> {
                    if (topRight == null || point.distanceTo(Point(width, 0f)) < topRight!!.distanceTo(Point(width, 0f))) {
                        topRight = point
                    }
                }
                !isTop && isLeft -> {
                    if (bottomLeft == null || point.distanceTo(Point(0f, height)) < bottomLeft!!.distanceTo(Point(0f, height))) {
                        bottomLeft = point
                    }
                }
                !isTop && !isLeft -> {
                    if (bottomRight == null || point.distanceTo(Point(width, height)) < bottomRight!!.distanceTo(Point(width, height))) {
                        bottomRight = point
                    }
                }
            }
        }
        
        // If any corner is missing, fall back to default rectangle
        if (topLeft == null || topRight == null || bottomLeft == null || bottomRight == null) {
            val margin = width * 0.05f
            return DocumentCorners(
                topLeft = Point(margin, margin),
                topRight = Point(width - margin, margin),
                bottomRight = Point(width - margin, height - margin),
                bottomLeft = Point(margin, height - margin)
            )
        }
        
        return DocumentCorners(topLeft, topRight, bottomRight, bottomLeft)
    }

    /**
     * Applies perspective transform to correct document skew.
     * @param source Source bitmap
     * @param corners The four corners of the document
     * @param outputWidth Desired output width
     * @param outputHeight Desired output height
     */
    fun applyPerspectiveTransform(
        source: Bitmap,
        corners: DocumentCorners,
        outputWidth: Int,
        outputHeight: Int
    ): Bitmap {
        // Use matching config to save memory if source is RGB_565
        val config = if (source.config == Bitmap.Config.RGB_565) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
        val output = Bitmap.createBitmap(outputWidth, outputHeight, config)
        
        // Destination points (the rectified rectangle)
        val dstPoints = floatArrayOf(
            0f, 0f,
            outputWidth.toFloat(), 0f,
            outputWidth.toFloat(), outputHeight.toFloat(),
            0f, outputHeight.toFloat()
        )
        
        // Source points (the detected corners)
        val srcPoints = corners.toFloatArray()
        
        // Calculate INVERSE matrix (Dst -> Src) for backward mapping
        val inverseMatrix = getPerspectiveTransform(dstPoints, srcPoints)
        
        // Sample source pixels using backward mapping
        // Use scanline processing to avoid huge memory spike of IntArray(width*height)
        val dstScanline = IntArray(outputWidth)
        
        for (y in 0 until outputHeight) {
            for (x in 0 until outputWidth) {
                // Map destination pixel (x,y) back to source image
                val srcPoint = applyMatrix(inverseMatrix, x.toFloat(), y.toFloat())
                val srcX = srcPoint.x.toInt()
                val srcY = srcPoint.y.toInt()
                
                if (srcX in 0 until source.width && srcY in 0 until source.height) {
                    // getPixel/setPixel on individual pixels is slow due to JNI calls.
                    // Scanline approach is a balance.
                    dstScanline[x] = source.getPixel(srcX, srcY)
                } else {
                    dstScanline[x] = Color.WHITE
                }
            }
            output.setPixels(dstScanline, 0, outputWidth, 0, y, outputWidth, 1)
        }
        
        return output
    }

    /**
     * Calculates the 3x3 perspective transform matrix from 4 pairs of points.
     * Solves the linear system using Gaussian elimination.
     * 
     * @param src Source points [x0, y0, x1, y1, x2, y2, x3, y3]
     * @param dst Destination points [x0, y0, x1, y1, x2, y2, x3, y3]
     */
    private fun getPerspectiveTransform(src: FloatArray, dst: FloatArray): FloatArray {
        // System of 8 equations for 8 unknowns (a..h), i is 1.
        // x' = (ax + by + c) / (gx + hy + 1)
        // y' = (dx + ey + f) / (gx + hy + 1)
        
        val matrix = Array(8) { DoubleArray(9) }
        
        for (i in 0 until 4) {
            val sx = src[i * 2].toDouble()
            val sy = src[i * 2 + 1].toDouble()
            val dx = dst[i * 2].toDouble()
            val dy = dst[i * 2 + 1].toDouble()
            
            // Equation 1 for x
            matrix[i][0] = sx
            matrix[i][1] = sy
            matrix[i][2] = 1.0
            matrix[i][3] = 0.0
            matrix[i][4] = 0.0
            matrix[i][5] = 0.0
            matrix[i][6] = -sx * dx
            matrix[i][7] = -sy * dx
            matrix[i][8] = dx
            
            // Equation 2 for y
            matrix[i + 4][0] = 0.0
            matrix[i + 4][1] = 0.0
            matrix[i + 4][2] = 0.0
            matrix[i + 4][3] = sx
            matrix[i + 4][4] = sy
            matrix[i + 4][5] = 1.0
            matrix[i + 4][6] = -sx * dy
            matrix[i + 4][7] = -sy * dy
            matrix[i + 4][8] = dy
        }

        // Gaussian elimination
        for (i in 0 until 8) {
            // Pivot
            var pivot = i
            for (j in i + 1 until 8) {
                if (abs(matrix[j][i]) > abs(matrix[pivot][i])) {
                    pivot = j
                }
            }
            
            // Swap rows
            val temp = matrix[i]
            matrix[i] = matrix[pivot]
            matrix[pivot] = temp
            
            // Normalize row
            val div = matrix[i][i]
            if (abs(div) < 1e-9) continue // Singular matrix?
            
            for (j in i until 9) {
                matrix[i][j] /= div
            }
            
            // Eliminate other rows
            for (k in 0 until 8) {
                if (k != i) {
                    val mul = matrix[k][i]
                    for (j in i until 9) {
                        matrix[k][j] -= mul * matrix[i][j]
                    }
                }
            }
        }
        
        // Extract results
        val result = FloatArray(9)
        for (i in 0 until 8) {
            result[i] = matrix[i][8].toFloat()
        }
        result[8] = 1f
        
        return result
    }

    private fun applyMatrix(matrix: FloatArray, x: Float, y: Float): Point {
        val w = matrix[6] * x + matrix[7] * y + matrix[8]
        // Avoid division by zero
        val safeW = if (abs(w) < 1e-5f) 1f else w
        return Point(
            (matrix[0] * x + matrix[1] * y + matrix[2]) / safeW,
            (matrix[3] * x + matrix[4] * y + matrix[5]) / safeW
        )
    }
}
