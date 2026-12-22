package com.example.autoreturn

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.Image
import kotlin.math.abs

data class MatchResult(
    val score: Float,
    val centerX: Float,
    val centerY: Float
)

object TemplateMatcher {
    fun loadAssetBitmap(context: Context, fileName: String): Bitmap? =
        runCatching {
            context.assets.open(fileName).use { BitmapFactory.decodeStream(it) }
        }.getOrNull()

    fun imageToBitmap(image: Image): Bitmap? {
        val plane = image.planes.firstOrNull() ?: return null
        val width = image.width
        val height = image.height
        if (width <= 0 || height <= 0) return null

        return runCatching {
            val pixelStride = plane.pixelStride.coerceAtLeast(1)
            val rowStride = plane.rowStride
            val rowPadding = (rowStride - pixelStride * width).coerceAtLeast(0)

            val buffer = plane.buffer
            buffer.rewind()

            val rawBitmap = Bitmap.createBitmap(
                width + rowPadding / pixelStride,
                height,
                Bitmap.Config.ARGB_8888
            )
            rawBitmap.copyPixelsFromBuffer(buffer)

            if (rowPadding == 0) {
                rawBitmap
            } else {
                val cropped = Bitmap.createBitmap(rawBitmap, 0, 0, width, height)
                rawBitmap.recycle()
                cropped
            }
        }.getOrNull()
    }

    fun findBestMatch(
        screen: Bitmap,
        template: Bitmap,
        step: Int = GameConfig.MATCH_STEP,
        scanTargetWidth: Int = GameConfig.SCAN_TARGET_WIDTH
    ): MatchResult? {
        if (screen.width <= 0 || screen.height <= 0 || template.width <= 0 || template.height <= 0) {
            return null
        }

        val scale = if (screen.width > scanTargetWidth) {
            scanTargetWidth.toFloat() / screen.width.toFloat()
        } else {
            1f
        }

        val workScreen = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                screen,
                (screen.width * scale).toInt().coerceAtLeast(1),
                (screen.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            screen
        }

        val tplW = (template.width * scale).toInt().coerceAtLeast(1)
        val tplH = (template.height * scale).toInt().coerceAtLeast(1)
        val workTemplate = if (tplW != template.width || tplH != template.height) {
            Bitmap.createScaledBitmap(template, tplW, tplH, true)
        } else {
            template
        }

        if (workTemplate.width > workScreen.width || workTemplate.height > workScreen.height) {
            if (workScreen !== screen) workScreen.recycle()
            if (workTemplate !== template) workTemplate.recycle()
            return null
        }

        val safeStep = step.coerceAtLeast(1)
        val maxX = workScreen.width - workTemplate.width
        val maxY = workScreen.height - workTemplate.height

        val screenPixels = IntArray(workScreen.width * workScreen.height)
        val tplPixels = IntArray(workTemplate.width * workTemplate.height)
        workScreen.getPixels(screenPixels, 0, workScreen.width, 0, 0, workScreen.width, workScreen.height)
        workTemplate.getPixels(tplPixels, 0, workTemplate.width, 0, 0, workTemplate.width, workTemplate.height)

        var bestDiff = Float.MAX_VALUE
        var bestX = 0
        var bestY = 0

        var y = 0
        while (y <= maxY) {
            var x = 0
            while (x <= maxX) {
                var diff = 0L
                var count = 0
                var ty = 0
                while (ty < workTemplate.height) {
                    val sRow = (y + ty) * workScreen.width
                    val tRow = ty * workTemplate.width
                    var tx = 0
                    while (tx < workTemplate.width) {
                        val sp = screenPixels[sRow + x + tx]
                        val tp = tplPixels[tRow + tx]
                        diff += abs(((sp ushr 16) and 0xFF) - ((tp ushr 16) and 0xFF))
                        diff += abs(((sp ushr 8) and 0xFF) - ((tp ushr 8) and 0xFF))
                        diff += abs((sp and 0xFF) - (tp and 0xFF))
                        count += 3
                        tx += safeStep
                    }
                    ty += safeStep
                }
                val avgDiff = diff.toFloat() / count.coerceAtLeast(1)
                if (avgDiff < bestDiff) {
                    bestDiff = avgDiff
                    bestX = x
                    bestY = y
                }
                x += safeStep
            }
            y += safeStep
        }

        val invScale = if (scale > 0f) 1f / scale else 1f
        val centerX = (bestX + workTemplate.width / 2f) * invScale
        val centerY = (bestY + workTemplate.height / 2f) * invScale
        val score = (1f - (bestDiff / 255f)).coerceIn(0f, 1f)

        if (workScreen !== screen) workScreen.recycle()
        if (workTemplate !== template) workTemplate.recycle()

        return MatchResult(score = score, centerX = centerX, centerY = centerY)
    }
}
